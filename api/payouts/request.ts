import type { VercelRequest, VercelResponse } from "@vercel/node";
import crypto from "node:crypto";
import { handlePreflight, jsonError, parseJsonBody, requireMethod } from "../_lib/http.js";
import {
  assertShopMember,
  getSupabaseAdmin,
  HttpAuthError,
  requireAuthenticatedUser,
} from "../_lib/supabase.js";

interface PayoutBody {
  shop_id?: string;
  amount_idr?: number;
  bank_name?: string;
  account_number?: string;
  account_holder?: string;
}

export default async function handler(req: VercelRequest, res: VercelResponse): Promise<void> {
  if (handlePreflight(req, res)) return;
  if (!requireMethod(req, res, "POST")) return;

  try {
    const user = await requireAuthenticatedUser(req);
    const body = parseJsonBody<PayoutBody>(req);

    if (!body.shop_id || !body.amount_idr || !body.bank_name || !body.account_number) {
      jsonError(res, 400, "shop_id, amount_idr, bank_name, and account_number are required");
      return;
    }

    const amount = Math.round(body.amount_idr);
    if (!Number.isFinite(amount) || amount < 10_000) {
      jsonError(res, 400, "Minimum payout is Rp 10.000");
      return;
    }

    // Strictly owner only for payouts
    await assertShopMember(body.shop_id, user.id, ["owner"]);

    const referenceId =
      String(req.headers["idempotency-key"] ?? "").trim() || `po-${crypto.randomUUID()}`;
    const maskedAccount =
      body.account_number.length > 4
        ? `****${body.account_number.slice(-4)}`
        : body.account_number;
    const destination = `${body.bank_name.trim()} ${maskedAccount}`;

    const supabase = getSupabaseAdmin();
    const { data: wallet, error } = await supabase.rpc("request_payout_atomic", {
      p_shop_id: body.shop_id,
      p_amount_idr: amount,
      p_reference_id: referenceId,
      p_destination: destination,
    });

    if (error) {
      jsonError(res, 409, error.message);
      return;
    }

    res.status(200).json({
      ok: true,
      reference_id: referenceId,
      destination,
      amount_idr: amount,
      wallet,
    });
  } catch (err) {
    if (err instanceof HttpAuthError) {
      jsonError(res, err.statusCode, err.message);
      return;
    }
    jsonError(res, 500, err instanceof Error ? err.message : "Payout request failed");
  }
}
