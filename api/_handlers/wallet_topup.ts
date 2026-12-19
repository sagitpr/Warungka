import type { VercelRequest, VercelResponse } from "@vercel/node";
import crypto from "node:crypto";
import { handlePreflight, jsonError, parseJsonBody, requireMethod } from "../_lib/http.js";
import { getSupabaseAdmin, HttpAuthError, requireAuthenticatedUser } from "../_lib/supabase.js";

interface TopUpBody {
  amount_idr?: number;
  channel_code?: string;
  idempotency_key?: string;
}

const ALLOWED_CHANNELS = new Set(["QRIS", "GOPAY", "OVO", "DANA", "SHOPEEPAY", "BANK"]);

export default async function handler(req: VercelRequest, res: VercelResponse): Promise<void> {
  if (handlePreflight(req, res)) return;
  if (!requireMethod(req, res, "POST")) return;

  try {
    const user = await requireAuthenticatedUser(req);
    const body = parseJsonBody<TopUpBody>(req);

    const amount = Math.round(body.amount_idr ?? 0);
    const channel = (body.channel_code ?? "QRIS").trim().toUpperCase();
    const headerKey = typeof req.headers["idempotency-key"] === "string"
      ? req.headers["idempotency-key"].trim()
      : "";
    const idempotencyKey = (body.idempotency_key ?? headerKey).trim() || `topup-${crypto.randomUUID()}`;

    if (!Number.isFinite(amount) || amount < 10_000) {
      jsonError(res, 400, "Minimal isi saldo adalah Rp 10.000");
      return;
    }
    if (!ALLOWED_CHANNELS.has(channel)) {
      jsonError(res, 400, `Kanal pembayaran tidak didukung: ${channel}`);
      return;
    }

    const supabase = getSupabaseAdmin();
    const { data: existing } = await supabase
      .from("wallet_topup_attempts")
      .select("*")
      .eq("idempotency_key", idempotencyKey)
      .maybeSingle();

    if (existing) {
      res.status(200).json({ ok: true, idempotent_replay: true, topup: existing });
      return;
    }

    const paymentCode = channel === "QRIS"
      ? `QRIS-WRK-${Date.now().toString().slice(-8)}`
      : `${channel}-8801${Math.floor(100000 + Math.random() * 899999)}`;

    const { data: created, error } = await supabase
      .from("wallet_topup_attempts")
      .insert({
        user_id: user.id,
        channel_code: channel,
        amount_idr: amount,
        status: "PENDING",
        payment_code: paymentCode,
        idempotency_key: idempotencyKey,
      })
      .select("*")
      .single();

    if (error || !created) {
      jsonError(res, 500, "Gagal membuat permintaan isi saldo", error?.message);
      return;
    }

    res.status(201).json({ ok: true, topup: created });
  } catch (err) {
    if (err instanceof HttpAuthError) {
      jsonError(res, err.statusCode, err.message);
      return;
    }
    jsonError(res, 500, err instanceof Error ? err.message : "Top-up request failed");
  }
}
