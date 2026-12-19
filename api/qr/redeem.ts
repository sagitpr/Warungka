import type { VercelRequest, VercelResponse } from "@vercel/node";
import { handlePreflight, jsonError, parseJsonBody, requireMethod } from "../_lib/http.js";
import {
  assertShopMember,
  getSupabaseAdmin,
  HttpAuthError,
  requireAuthenticatedUser,
} from "../_lib/supabase.js";

interface RedeemQrBody {
  shop_id?: string;
  member_code?: string;
  action_type?: "VISIT_COINS" | "ORDER_PICKUP";
  order_id?: string | null;
  coins_awarded?: number;
  idempotency_key?: string;
}

const DEFAULT_VISIT_COINS = 25;
const VISIT_COOLDOWN_MINUTES = 10;

export default async function handler(req: VercelRequest, res: VercelResponse): Promise<void> {
  if (handlePreflight(req, res)) return;
  if (!requireMethod(req, res, "POST")) return;

  try {
    const user = await requireAuthenticatedUser(req);
    const body = parseJsonBody<RedeemQrBody>(req);

    const shopId = (body.shop_id ?? "").trim();
    const memberCode = (body.member_code ?? "").trim().toUpperCase();
    const actionType = body.action_type ?? "VISIT_COINS";
    const orderId = body.order_id?.trim() || null;
    const headerKey = typeof req.headers["idempotency-key"] === "string"
      ? req.headers["idempotency-key"].trim()
      : "";
    const idempotencyKey = (body.idempotency_key ?? headerKey).trim();

    if (!shopId) {
      jsonError(res, 400, "shop_id wajib diisi");
      return;
    }
    if (!memberCode.startsWith("WRK-") || memberCode.length < 6) {
      jsonError(res, 400, "Format member_code tidak valid (contoh: WRK-XXXX)");
      return;
    }
    if (actionType !== "VISIT_COINS" && actionType !== "ORDER_PICKUP") {
      jsonError(res, 400, "action_type harus VISIT_COINS atau ORDER_PICKUP");
      return;
    }
    if (!idempotencyKey) {
      jsonError(res, 400, "idempotency_key wajib dikirim");
      return;
    }

    // Verify caller is owner/staff of shop_id
    await assertShopMember(shopId, user.id, ["owner", "staff"]);

    const coinsAwarded = actionType === "VISIT_COINS"
      ? Math.max(1, Math.min(100, Math.floor(body.coins_awarded ?? DEFAULT_VISIT_COINS)))
      : 0;

    const supabase = getSupabaseAdmin();
    const { data, error } = await supabase.rpc("redeem_member_qr_atomic", {
      p_shop_id: shopId,
      p_member_code: memberCode,
      p_action_type: actionType,
      p_order_id: orderId,
      p_coins_awarded: coinsAwarded,
      p_idempotency_key: idempotencyKey,
      p_scanned_by: user.id,
      p_cooldown_minutes: VISIT_COOLDOWN_MINUTES,
    });

    if (error) {
      jsonError(res, 500, "Gagal memproses scan QR member", error.message);
      return;
    }

    const result = data as { status?: string; scan?: unknown; last_scan_at?: string };
    if (result?.status === "COOLDOWN") {
      res.status(429).json({
        ok: false,
        status: "COOLDOWN",
        message: `Member sudah discan dalam ${VISIT_COOLDOWN_MINUTES} menit terakhir`,
        last_scan_at: result.last_scan_at ?? null,
      });
      return;
    }

    res.status(200).json({
      ok: true,
      status: result?.status ?? "OK",
      coins_awarded: result?.status === "DUPLICATE" ? 0 : coinsAwarded,
      scan: result?.scan ?? null,
    });
  } catch (err) {
    if (err instanceof HttpAuthError) {
      jsonError(res, err.statusCode, err.message);
      return;
    }
    const message = err instanceof Error ? err.message : "Internal server error";
    jsonError(res, 500, "Internal server error", message);
  }
}
