import type { VercelRequest, VercelResponse } from "@vercel/node";
import crypto from "node:crypto";
import { handlePreflight, jsonError, parseJsonBody, requireMethod } from "../_lib/http.js";
import { getSupabaseAdmin, HttpAuthError, requireAuthenticatedUser } from "../_lib/supabase.js";

interface WalletEntryBody {
  tx_type?: "CREDIT" | "DEBIT";
  amount_idr?: number;
  title?: string;
  reference_id?: string;
  idempotency_key?: string;
}

export default async function handler(req: VercelRequest, res: VercelResponse): Promise<void> {
  if (handlePreflight(req, res)) return;
  if (!requireMethod(req, res, "POST")) return;

  try {
    const user = await requireAuthenticatedUser(req);
    const body = parseJsonBody<WalletEntryBody>(req);

    const txType = (body.tx_type ?? "").toUpperCase();
    const amount = Math.round(body.amount_idr ?? 0);
    const idempotencyKey = (body.idempotency_key ?? "").trim() || `wtx-${crypto.randomUUID()}`;

    if (txType !== "CREDIT" && txType !== "DEBIT") {
      jsonError(res, 400, "tx_type must be CREDIT or DEBIT");
      return;
    }
    if (!Number.isFinite(amount) || amount <= 0) {
      jsonError(res, 400, "amount_idr must be positive");
      return;
    }

    const supabase = getSupabaseAdmin();
    const { data, error } = await supabase.rpc("apply_wallet_entry_atomic", {
      p_user_id: user.id,
      p_tx_type: txType,
      p_amount_idr: amount,
      p_title: body.title ?? (txType === "CREDIT" ? "Isi Saldo" : "Pembayaran"),
      p_reference_id: body.reference_id ?? "",
      p_idempotency_key: idempotencyKey,
    });

    if (error) {
      jsonError(res, 400, error.message);
      return;
    }

    res.status(200).json({
      ok: true,
      balance_idr: Number((data as Record<string, unknown>)?.balance_idr ?? 0),
      result: data,
    });
  } catch (err) {
    if (err instanceof HttpAuthError) {
      jsonError(res, err.statusCode, err.message);
      return;
    }
    jsonError(res, 500, err instanceof Error ? err.message : "Wallet entry failed");
  }
}
