import type { VercelRequest, VercelResponse } from "@vercel/node";
import { handlePreflight, jsonError, parseJsonBody, requireMethod } from "../../_lib/http.js";
import {
  type ActorRole,
  type FulfillmentType,
  isValidTransition,
  type OrderStatus,
} from "../../_lib/orderStateMachine.js";
import {
  assertShopMember,
  getSupabaseAdmin,
  HttpAuthError,
  requireAuthenticatedUser,
} from "../../_lib/supabase.js";

interface TransitionBody {
  next_status?: OrderStatus;
  tracking_number?: string;
  handover_proof_path?: string;
  cancel_reason?: string;
}

export default async function handler(req: VercelRequest, res: VercelResponse): Promise<void> {
  if (handlePreflight(req, res)) return;
  if (!requireMethod(req, res, "POST")) return;

  try {
    const user = await requireAuthenticatedUser(req);
    const orderId = String(req.query.id ?? "").trim();
    const body = parseJsonBody<TransitionBody>(req);

    if (!orderId || !body.next_status) {
      jsonError(res, 400, "Missing order id or next_status");
      return;
    }

    const supabase = getSupabaseAdmin();
    const { data: order, error } = await supabase
      .from("orders")
      .select("*")
      .eq("id", orderId)
      .single();

    if (error || !order) {
      jsonError(res, 404, "Order not found");
      return;
    }

    let actorRole: ActorRole;
    if (order.buyer_id === user.id) {
      actorRole = "buyer";
    } else {
      actorRole = await assertShopMember(String(order.shop_id), user.id);
    }

    const check = isValidTransition(
      order.status as OrderStatus,
      body.next_status,
      order.fulfillment_type as FulfillmentType,
      actorRole
    );
    if (!check.allowed) {
      jsonError(res, 409, check.reason ?? "Invalid order transition");
      return;
    }

    const updatePatch: Record<string, unknown> = {
      status: body.next_status,
      updated_at: new Date().toISOString(),
    };
    if (body.tracking_number) updatePatch.tracking_number = body.tracking_number.trim();
    if (body.handover_proof_path) updatePatch.handover_proof_path = body.handover_proof_path.trim();
    if (body.cancel_reason) updatePatch.cancel_reason = body.cancel_reason.trim();

    const { data: updated, error: updateErr } = await supabase
      .from("orders")
      .update(updatePatch)
      .eq("id", orderId)
      .eq("status", order.status)
      .select("*")
      .single();

    if (updateErr || !updated) {
      jsonError(res, 409, "Order status changed concurrently; retry", updateErr?.message);
      return;
    }

    // Release escrow atomically when order reaches COMPLETED
    if (body.next_status === "COMPLETED") {
      await supabase.rpc("release_order_escrow", { p_order_id: orderId });
    }

    // Record refund debit in ledger when refunding a previously paid order
    if (body.next_status === "REFUNDED" && order.status !== "UNPAID") {
      const { error: refundLedgerErr } = await supabase.from("wallet_ledger").insert({
        shop_id: order.shop_id,
        entry_type: "REFUND_DEBIT",
        amount_idr: -Number(order.total_idr),
        reference_id: orderId,
        note: `Refund pesanan ${order.order_number}`,
      });
      if (!refundLedgerErr) {
        const { data: wallet } = await supabase
          .from("wallet_accounts")
          .select("pending_idr")
          .eq("shop_id", order.shop_id)
          .maybeSingle();
        await supabase
          .from("wallet_accounts")
          .update({
            pending_idr: Math.max(0, Number(wallet?.pending_idr ?? 0) - Number(order.total_idr)),
            updated_at: new Date().toISOString(),
          })
          .eq("shop_id", order.shop_id);
      }
    }

    res.status(200).json({ order: updated });
  } catch (err) {
    if (err instanceof HttpAuthError) {
      jsonError(res, err.statusCode, err.message);
      return;
    }
    jsonError(res, 500, err instanceof Error ? err.message : "Order transition failed");
  }
}
