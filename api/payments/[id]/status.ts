import type { VercelRequest, VercelResponse } from "@vercel/node";
import { handlePreflight, jsonError, requireMethod } from "../../_lib/http.js";
import { getPaymentProvider } from "../../_lib/paymentProvider.js";
import {
  assertShopMember,
  getSupabaseAdmin,
  HttpAuthError,
  requireAuthenticatedUser,
} from "../../_lib/supabase.js";

export default async function handler(req: VercelRequest, res: VercelResponse): Promise<void> {
  if (handlePreflight(req, res)) return;
  if (!requireMethod(req, res, "GET")) return;

  try {
    const user = await requireAuthenticatedUser(req);
    const paymentId = String(req.query.id ?? "").trim();
    if (!paymentId) {
      jsonError(res, 400, "Missing payment id");
      return;
    }

    const supabase = getSupabaseAdmin();
    const { data: attempt, error } = await supabase
      .from("payment_attempts")
      .select("*, orders!inner(id, shop_id, buyer_id, order_number, status, total_idr)")
      .eq("id", paymentId)
      .single();

    if (error || !attempt) {
      jsonError(res, 404, "Payment attempt not found");
      return;
    }

    const order = attempt.orders as {
      id: string;
      shop_id: string;
      buyer_id: string;
      order_number: string;
      status: string;
      total_idr: number;
    };

    if (order.buyer_id !== user.id) {
      await assertShopMember(order.shop_id, user.id);
    }

    let currentStatus = String(attempt.status);
    let paidAt = attempt.paid_at as string | null;

    if (currentStatus === "PENDING") {
      const adapter = getPaymentProvider(String(attempt.provider_name));
      const polled = await adapter.fetchStatus(String(attempt.external_ref));
      if (polled.status !== currentStatus) {
        currentStatus = polled.status;
        paidAt = polled.paidAt ?? (currentStatus === "PAID" ? new Date().toISOString() : null);

        await supabase
          .from("payment_attempts")
          .update({
            status: currentStatus,
            paid_at: paidAt,
            payload_json: polled.rawPayload,
            updated_at: new Date().toISOString(),
          })
          .eq("id", attempt.id);

        if (currentStatus === "PAID" && order.status === "UNPAID") {
          await supabase
            .from("orders")
            .update({ status: "PAID", updated_at: new Date().toISOString() })
            .eq("id", order.id);

          // Hold funds in shop escrow pending_idr (idempotent ledger insert)
          const { error: ledgerErr } = await supabase.from("wallet_ledger").insert({
            shop_id: order.shop_id,
            entry_type: "ESCROW_HOLD",
            amount_idr: order.total_idr,
            reference_id: order.id,
            note: `Dana ditahan untuk pesanan ${order.order_number}`,
          });
          if (!ledgerErr) {
            const { data: wallet } = await supabase
              .from("wallet_accounts")
              .select("pending_idr")
              .eq("shop_id", order.shop_id)
              .single();
            await supabase
              .from("wallet_accounts")
              .upsert({
                shop_id: order.shop_id,
                pending_idr: Number(wallet?.pending_idr ?? 0) + Number(order.total_idr),
                updated_at: new Date().toISOString(),
              });
          }
        }
      }
    }

    res.status(200).json({
      id: attempt.id,
      order_id: order.id,
      provider_name: attempt.provider_name,
      external_ref: attempt.external_ref,
      amount_idr: attempt.amount_idr,
      status: currentStatus,
      order_status: currentStatus === "PAID" && order.status === "UNPAID" ? "PAID" : order.status,
      paid_at: paidAt,
    });
  } catch (err) {
    if (err instanceof HttpAuthError) {
      jsonError(res, err.statusCode, err.message);
      return;
    }
    jsonError(res, 500, err instanceof Error ? err.message : "Failed to fetch payment status");
  }
}
