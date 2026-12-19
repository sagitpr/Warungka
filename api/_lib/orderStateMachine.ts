export type OrderStatus =
  | "UNPAID"
  | "PAID"
  | "PACKING"
  | "READY_FOR_PICKUP"
  | "SHIPPED"
  | "COMPLETED"
  | "CANCELLED"
  | "REFUNDED";

export type FulfillmentType = "PICKUP" | "DELIVERY";
export type ActorRole = "buyer" | "owner" | "staff" | "system";

const TRANSITIONS: Record<OrderStatus, OrderStatus[]> = {
  UNPAID: ["PAID", "CANCELLED"],
  PAID: ["PACKING", "READY_FOR_PICKUP", "SHIPPED", "CANCELLED", "REFUNDED"],
  PACKING: ["READY_FOR_PICKUP", "SHIPPED", "CANCELLED", "REFUNDED"],
  READY_FOR_PICKUP: ["COMPLETED", "CANCELLED", "REFUNDED"],
  SHIPPED: ["COMPLETED", "REFUNDED"],
  COMPLETED: [],
  CANCELLED: [],
  REFUNDED: [],
};

export function isValidTransition(
  from: OrderStatus,
  to: OrderStatus,
  fulfillment: FulfillmentType,
  role: ActorRole
): { allowed: boolean; reason?: string } {
  if (!TRANSITIONS[from]?.includes(to)) {
    return { allowed: false, reason: `Cannot transition order from ${from} to ${to}` };
  }
  if (to === "READY_FOR_PICKUP" && fulfillment !== "PICKUP") {
    return { allowed: false, reason: "READY_FOR_PICKUP is only valid for PICKUP orders" };
  }
  if (to === "SHIPPED" && fulfillment !== "DELIVERY") {
    return { allowed: false, reason: "SHIPPED is only valid for DELIVERY orders" };
  }
  if ((to === "PACKING" || to === "READY_FOR_PICKUP" || to === "SHIPPED") && role === "buyer") {
    return { allowed: false, reason: "Only shop members can process or ship orders" };
  }
  if (to === "REFUNDED" && role !== "owner" && role !== "system") {
    return { allowed: false, reason: "Only shop owner or system can issue refunds" };
  }
  if (to === "COMPLETED" && from === "SHIPPED" && role !== "buyer" && role !== "system" && role !== "owner") {
    return { allowed: false, reason: "Order completion requires buyer confirmation or owner override" };
  }
  return { allowed: true };
}
