import type { VercelRequest, VercelResponse } from "@vercel/node";
import { jsonError, readRawBody, requireMethod } from "../../_lib/http.js";
import { getPaymentProvider, WebhookSignatureError } from "../../_lib/paymentProvider.js";
import { getSupabaseAdmin } from "../../_lib/supabase.js";

export default async function handler(req: VercelRequest, res: VercelResponse): Promise<void> {
  if (!requireMethod(req, res, "POST")) return;

  const provider = String(req.query.provider ?? "").trim().toLowerCase();
  if (!provider || provider === "midtrans") {
    jsonError(res, 400, "Unsupported payment webhook provider");
    return;
  }

  const supabase = getSupabaseAdmin();

  try {
    const rawBody = readRawBody(req);
    const adapter = getPaymentProvider(provider);
    const verified = adapter.verifyAndParseWebhook(rawBody, req.headers);

    // Idempotency gate via unique constraint on webhooks_events.idempotency_key
    const { data: insertedEvent, error: eventInsertErr } = await supabase
      .from("webhooks_events")
      .insert({
        provider_name: verified.providerName,
        external_ref: verified.externalRef,
        idempotency_key: verified.idempotencyKey,
        status: "RECEIVED",
        payload_json: verified.payload,
      })
      .select("id")
      .single();

    if (eventInsertErr) {
      // Duplicate key (23505) = already processed, acknowledge 200 idempotently
      if (eventInsertErr.code === "23505") {
        res.status(200).json({ ok: true, idempotent_replay: true });
        return;
      }
      jsonError(res, 500, "Failed to log webhook event", eventInsertErr.message);
      return;
    }

    const { data: attempt, error: attemptErr } = await supabase
      .from("payment_attempts")
      .select("*, orders!inner(id, shop_id, order_number, status, total_idr)")
      .eq("provider_name", verified.providerName)
      .eq("external_ref", verified.externalRef)
      .maybeSingle();

    if (attemptErr || !attempt) {
      await supabase
        .from("webhooks_events")
        .update({
          status: "IGNORED",
          error_message: "Matching payment_attempt not found",
          processed_at: new Date().toISOString(),
        })
        .eq("id", insertedEvent.id);
      res.status(200).json({ ok: true, ignored: true });
      return;
    }

    const order = attempt.orders as {
      id: string;
      shop_id: string;
      order_number: string;
      status: string;
      total_idr: number;
    };

    await supabase
      .from("payment_attempts")
      .update({
        status: verified.status,
        paid_at: verified.paidAt,
        payload_json: verified.payload,
        updated_at: new Date().toISOString(),
      })
      .eq("id", attempt.id);

    if (verified.status === "PAID" && order.status === "UNPAID") {
      await supabase
        .from("orders")
        .update({ status: "PAID", updated_at: new Date().toISOString() })
        .eq("id", order.id);

      const { error: ledgerErr } = await supabase.from("wallet_ledger").insert({
        shop_id: order.shop_id,
        entry_type: "ESCROW_HOLD",
        amount_idr: order.total_idr,
        reference_id: order.id,
        note: `Pembayaran terverifikasi (${verified.providerName}) untuk ${order.order_number}`,
      });

      if (!ledgerErr) {
        const { data: wallet } = await supabase
          .from("wallet_accounts")
          .select("pending_idr")
          .eq("shop_id", order.shop_id)
          .maybeSingle();

        await supabase.from("wallet_accounts").upsert({
          shop_id: order.shop_id,
          pending_idr: Number(wallet?.pending_idr ?? 0) + Number(order.total_idr),
          updated_at: new Date().toISOString(),
        });
      }
    } else if (verified.status === "EXPIRED" && order.status === "UNPAID") {
      await supabase
        .from("orders")
        .update({
          status: "CANCELLED",
          cancel_reason: "Pembayaran kedaluwarsa",
          updated_at: new Date().toISOString(),
        })
        .eq("id", order.id);
    }

    await supabase
      .from("webhooks_events")
      .update({ status: "PROCESSED", processed_at: new Date().toISOString() })
      .eq("id", insertedEvent.id);

    res.status(200).json({ ok: true, status: verified.status, order_id: order.id });
  } catch (err) {
    if (err instanceof WebhookSignatureError) {
      jsonError(res, 401, err.message);
      return;
    }
    jsonError(res, 400, err instanceof Error ? err.message : "Webhook processing failed");
  }
}
