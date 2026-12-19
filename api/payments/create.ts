import type { VercelRequest, VercelResponse } from "@vercel/node";
import crypto from "node:crypto";
import { handlePreflight, jsonError, parseJsonBody, requireMethod } from "../_lib/http.js";
import { getPaymentProvider } from "../_lib/paymentProvider.js";
import { getSupabaseAdmin, HttpAuthError, requireAuthenticatedUser } from "../_lib/supabase.js";

interface CreatePaymentBody {
  order_id?: string;
  shop_id?: string;
  fulfillment_type?: "PICKUP" | "DELIVERY";
  items?: Array<{ product_id: string; quantity: number }>;
  shipping_idr?: number;
  discount_idr?: number;
  delivery_address?: string;
  provider_name?: string;
}

export default async function handler(req: VercelRequest, res: VercelResponse): Promise<void> {
  if (handlePreflight(req, res)) return;
  if (!requireMethod(req, res, "POST")) return;

  try {
    const user = await requireAuthenticatedUser(req);
    const body = parseJsonBody<CreatePaymentBody>(req);
    const supabase = getSupabaseAdmin();

    const idempotencyKey =
      String(req.headers["idempotency-key"] ?? "").trim() || `pay-${crypto.randomUUID()}`;

    // Idempotent replay check
    const { data: existingAttempt } = await supabase
      .from("payment_attempts")
      .select("*")
      .eq("idempotency_key", idempotencyKey)
      .maybeSingle();

    if (existingAttempt) {
      res.status(200).json({ payment: existingAttempt, idempotent_replay: true });
      return;
    }

    let order: Record<string, unknown> | null = null;

    if (body.order_id) {
      const { data, error } = await supabase
        .from("orders")
        .select("*")
        .eq("id", body.order_id)
        .eq("buyer_id", user.id)
        .single();
      if (error || !data) {
        jsonError(res, 404, "Order not found or does not belong to user");
        return;
      }
      if (data.status !== "UNPAID") {
        jsonError(res, 409, `Order cannot be paid in status ${data.status}`);
        return;
      }
      order = data as Record<string, unknown>;
    } else {
      if (!body.shop_id || !body.fulfillment_type || !body.items?.length) {
        jsonError(res, 400, "Provide order_id OR (shop_id, fulfillment_type, items)");
        return;
      }
      const { data: createdOrder, error: rpcError } = await supabase.rpc("checkout_order_atomic", {
        p_buyer_id: user.id,
        p_shop_id: body.shop_id,
        p_fulfillment_type: body.fulfillment_type,
        p_items: body.items,
        p_shipping_idr: Math.max(0, Math.round(body.shipping_idr ?? 0)),
        p_discount_idr: Math.max(0, Math.round(body.discount_idr ?? 0)),
        p_delivery_address: body.delivery_address ?? "",
      });
      if (rpcError || !createdOrder) {
        jsonError(res, 400, rpcError?.message ?? "Atomic checkout failed");
        return;
      }
      order = createdOrder as Record<string, unknown>;
    }

    const adapter = getPaymentProvider(body.provider_name);
    const charge = await adapter.createCharge({
      orderId: String(order.id),
      orderNumber: String(order.order_number),
      amountIdr: Number(order.total_idr),
      customerEmail: user.email ?? "buyer@warungka.app",
      idempotencyKey,
    });

    let updatedBalanceIdr: number | undefined;
    if ((body.provider_name ?? "").toLowerCase() === "wallet") {
      const totalIdr = Math.round(Number(order.total_idr));
      const { data: walletRes, error: debitErr } = await supabase.rpc("checkout_wallet_to_shop_atomic", {
        p_buyer_id: user.id,
        p_shop_id: String(order.shop_id),
        p_order_id: String(order.id),
        p_order_number: String(order.order_number),
        p_total_idr: totalIdr,
        p_seller_credit_idr: totalIdr,
        p_instant_settle: false,
        p_idempotency_key: String(order.id),
      });
      if (debitErr) {
        // Cancel order if wallet debit fails so unpaid order is not stuck as paid
        await supabase
          .from("orders")
          .update({ status: "CANCELLED", cancel_reason: debitErr.message, updated_at: new Date().toISOString() })
          .eq("id", order.id);
        jsonError(res, 400, debitErr.message);
        return;
      }
      updatedBalanceIdr = Number((walletRes as Record<string, unknown>)?.buyer_balance_idr ?? 0);
      await supabase
        .from("orders")
        .update({ status: "PAID", payment_method: "Saldo WarungKa", updated_at: new Date().toISOString() })
        .eq("id", order.id);
      order.status = "PAID";
    }

    const { data: attempt, error: insertError } = await supabase
      .from("payment_attempts")
      .insert({
        order_id: order.id,
        provider_name: charge.providerName,
        external_ref: charge.externalRef,
        amount_idr: Number(order.total_idr),
        status: (body.provider_name ?? "").toLowerCase() === "wallet" ? "PAID" : charge.status,
        idempotency_key: idempotencyKey,
        checkout_url: charge.checkoutUrl,
        qr_string: charge.qrString,
        payload_json: charge.rawPayload,
      })
      .select("*")
      .single();

    if (insertError || !attempt) {
      jsonError(res, 500, "Failed to record payment attempt", insertError?.message);
      return;
    }

    res.status(201).json({
      order,
      payment: attempt,
      ...(updatedBalanceIdr !== undefined ? { balance_idr: updatedBalanceIdr } : {}),
    });
  } catch (err) {
    if (err instanceof HttpAuthError) {
      jsonError(res, err.statusCode, err.message);
      return;
    }
    jsonError(res, 500, err instanceof Error ? err.message : "Payment creation failed");
  }
}
