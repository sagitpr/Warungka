import crypto from "node:crypto";
import type { IncomingHttpHeaders } from "node:http";
import { getEnv, getWebhookSecret } from "./env.js";

export type NormalizedPaymentStatus = "PENDING" | "PAID" | "FAILED" | "EXPIRED" | "REFUNDED";

export interface CreateChargeInput {
  orderId: string;
  orderNumber: string;
  amountIdr: number;
  customerEmail: string;
  idempotencyKey: string;
}

export interface CreateChargeResult {
  providerName: string;
  externalRef: string;
  status: NormalizedPaymentStatus;
  checkoutUrl: string | null;
  qrString: string | null;
  rawPayload: Record<string, unknown>;
}

export interface ProviderStatusResult {
  externalRef: string;
  status: NormalizedPaymentStatus;
  paidAt: string | null;
  rawPayload: Record<string, unknown>;
}

export interface VerifiedWebhookEvent {
  providerName: string;
  externalRef: string;
  idempotencyKey: string;
  status: NormalizedPaymentStatus;
  paidAt: string | null;
  payload: Record<string, unknown>;
}

/**
 * Multi-provider payment abstraction (NO Midtrans).
 * Implement this interface to plug in Xendit, Duitku, Tripay, or bank QRIS gateway.
 */
export interface PaymentProviderAdapter {
  readonly name: string;
  createCharge(input: CreateChargeInput): Promise<CreateChargeResult>;
  fetchStatus(externalRef: string): Promise<ProviderStatusResult>;
  verifyAndParseWebhook(rawBody: string, headers: IncomingHttpHeaders): VerifiedWebhookEvent;
}

function timingSafeHexEqual(expected: string, actual: string): boolean {
  if (!expected || !actual) return false;
  const a = Buffer.from(expected, "utf8");
  const b = Buffer.from(actual, "utf8");
  if (a.length !== b.length) return false;
  return crypto.timingSafeEqual(a, b);
}

/**
 * Generic HMAC-SHA256 QRIS / Direct Provider adapter.
 * Calls PAYMENT_PROVIDER_BASE_URL if configured, otherwise generates deterministic
 * internal QRIS reference ready for webhook verification.
 */
class HmacQrisAdapter implements PaymentProviderAdapter {
  readonly name = "qris_hmac";

  async createCharge(input: CreateChargeInput): Promise<CreateChargeResult> {
    const env = getEnv();
    const externalRef = `QRS-${input.orderNumber}`;

    if (env.providerBaseUrl && env.providerApiKey) {
      const response = await fetch(`${env.providerBaseUrl.replace(/\/$/, "")}/charges`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${env.providerApiKey}`,
          "Idempotency-Key": input.idempotencyKey,
        },
        body: JSON.stringify({
          reference: externalRef,
          amount_idr: input.amountIdr,
          order_number: input.orderNumber,
          customer_email: input.customerEmail,
        }),
      });
      if (!response.ok) {
        throw new Error(`Payment provider charge failed with HTTP ${response.status}`);
      }
      const data = (await response.json()) as Record<string, unknown>;
      return {
        providerName: this.name,
        externalRef: String(data.external_ref ?? externalRef),
        status: normalizeStatus(String(data.status ?? "PENDING")),
        checkoutUrl: data.checkout_url ? String(data.checkout_url) : null,
        qrString: data.qr_string ? String(data.qr_string) : null,
        rawPayload: data,
      };
    }

    const qrString = `00020101021226380012ID.WARUNGKA.QR0118${externalRef}5303360540${input.amountIdr}5802ID5909WARUNGKA6304`;
    return {
      providerName: this.name,
      externalRef,
      status: "PENDING",
      checkoutUrl: null,
      qrString,
      rawPayload: { mode: "direct_qris", external_ref: externalRef, amount_idr: input.amountIdr },
    };
  }

  async fetchStatus(externalRef: string): Promise<ProviderStatusResult> {
    const env = getEnv();
    if (env.providerBaseUrl && env.providerApiKey) {
      const response = await fetch(
        `${env.providerBaseUrl.replace(/\/$/, "")}/charges/${encodeURIComponent(externalRef)}`,
        { headers: { Authorization: `Bearer ${env.providerApiKey}` } }
      );
      if (!response.ok) {
        throw new Error(`Provider status lookup failed with HTTP ${response.status}`);
      }
      const data = (await response.json()) as Record<string, unknown>;
      return {
        externalRef,
        status: normalizeStatus(String(data.status ?? "PENDING")),
        paidAt: data.paid_at ? String(data.paid_at) : null,
        rawPayload: data,
      };
    }
    return { externalRef, status: "PENDING", paidAt: null, rawPayload: { mode: "local_poll" } };
  }

  verifyAndParseWebhook(rawBody: string, headers: IncomingHttpHeaders): VerifiedWebhookEvent {
    const secret = getWebhookSecret(this.name);
    if (!secret) {
      throw new Error("Missing PAYMENT_WEBHOOK_SECRET_QRIS_HMAC");
    }
    const sigHeader = String(headers["x-signature"] ?? "").trim().toLowerCase();
    const expectedSig = crypto.createHmac("sha256", secret).update(rawBody, "utf8").digest("hex");
    if (!timingSafeHexEqual(expectedSig, sigHeader)) {
      throw new WebhookSignatureError("Invalid HMAC-SHA256 webhook signature");
    }
    const payload = JSON.parse(rawBody) as Record<string, unknown>;
    const externalRef = String(payload.external_ref ?? payload.reference ?? "").trim();
    if (!externalRef) {
      throw new Error("Webhook payload missing external_ref");
    }
    const status = normalizeStatus(String(payload.status ?? "PENDING"));
    const eventId = String(payload.event_id ?? payload.idempotency_key ?? `${externalRef}:${status}`);
    return {
      providerName: this.name,
      externalRef,
      idempotencyKey: `${this.name}:${eventId}`,
      status,
      paidAt: status === "PAID" ? String(payload.paid_at ?? new Date().toISOString()) : null,
      payload,
    };
  }
}

/**
 * Xendit-compatible webhook token adapter (callback token verification).
 */
class XenditAdapter implements PaymentProviderAdapter {
  readonly name = "xendit";

  async createCharge(input: CreateChargeInput): Promise<CreateChargeResult> {
    const env = getEnv();
    if (!env.providerApiKey) {
      throw new Error("Missing PAYMENT_PROVIDER_API_KEY for xendit adapter");
    }
    const base = env.providerBaseUrl || "https://api.xendit.co";
    const basicAuth = Buffer.from(`${env.providerApiKey}:`).toString("base64");
    const response = await fetch(`${base.replace(/\/$/, "")}/v2/invoices`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: `Basic ${basicAuth}`,
      },
      body: JSON.stringify({
        external_id: input.orderNumber,
        amount: input.amountIdr,
        payer_email: input.customerEmail,
        currency: "IDR",
        description: `WarungKa Order ${input.orderNumber}`,
      }),
    });
    if (!response.ok) {
      throw new Error(`Xendit invoice creation failed with HTTP ${response.status}`);
    }
    const data = (await response.json()) as Record<string, unknown>;
    return {
      providerName: this.name,
      externalRef: String(data.external_id ?? input.orderNumber),
      status: normalizeStatus(String(data.status ?? "PENDING")),
      checkoutUrl: data.invoice_url ? String(data.invoice_url) : null,
      qrString: null,
      rawPayload: data,
    };
  }

  async fetchStatus(externalRef: string): Promise<ProviderStatusResult> {
    const env = getEnv();
    if (!env.providerApiKey) {
      return { externalRef, status: "PENDING", paidAt: null, rawPayload: {} };
    }
    const base = env.providerBaseUrl || "https://api.xendit.co";
    const basicAuth = Buffer.from(`${env.providerApiKey}:`).toString("base64");
    const response = await fetch(
      `${base.replace(/\/$/, "")}/v2/invoices?external_id=${encodeURIComponent(externalRef)}`,
      { headers: { Authorization: `Basic ${basicAuth}` } }
    );
    if (!response.ok) {
      throw new Error(`Xendit status lookup failed with HTTP ${response.status}`);
    }
    const list = (await response.json()) as Array<Record<string, unknown>>;
    const inv = list[0] ?? {};
    return {
      externalRef,
      status: normalizeStatus(String(inv.status ?? "PENDING")),
      paidAt: inv.paid_at ? String(inv.paid_at) : null,
      rawPayload: inv,
    };
  }

  verifyAndParseWebhook(rawBody: string, headers: IncomingHttpHeaders): VerifiedWebhookEvent {
    const secret = getWebhookSecret(this.name);
    if (!secret) {
      throw new Error("Missing PAYMENT_WEBHOOK_SECRET_XENDIT");
    }
    const callbackToken = String(headers["x-callback-token"] ?? "").trim();
    if (!timingSafeHexEqual(secret, callbackToken)) {
      throw new WebhookSignatureError("Invalid Xendit callback token");
    }
    const payload = JSON.parse(rawBody) as Record<string, unknown>;
    const externalRef = String(payload.external_id ?? "").trim();
    if (!externalRef) {
      throw new Error("Webhook payload missing external_id");
    }
    const status = normalizeStatus(String(payload.status ?? "PENDING"));
    const eventId = String(payload.id ?? `${externalRef}:${status}`);
    return {
      providerName: this.name,
      externalRef,
      idempotencyKey: `${this.name}:${eventId}`,
      status,
      paidAt: status === "PAID" ? String(payload.paid_at ?? new Date().toISOString()) : null,
      payload,
    };
  }
}

export class WebhookSignatureError extends Error {
  constructor(message: string) {
    super(message);
    this.name = "WebhookSignatureError";
  }
}

export function normalizeStatus(raw: string): NormalizedPaymentStatus {
  switch (raw.trim().toUpperCase()) {
    case "PAID":
    case "SETTLED":
    case "SUCCESS":
    case "SUCCEEDED":
    case "COMPLETED":
      return "PAID";
    case "EXPIRED":
      return "EXPIRED";
    case "FAILED":
    case "DENIED":
      return "FAILED";
    case "REFUNDED":
      return "REFUNDED";
    default:
      return "PENDING";
  }
}

export function getPaymentProvider(providerName?: string): PaymentProviderAdapter {
  const chosen = (providerName || getEnv().defaultPaymentProvider).toLowerCase();
  if (chosen === "midtrans") {
    throw new Error("Midtrans is disabled by policy. Use qris_hmac or xendit.");
  }
  switch (chosen) {
    case "xendit":
      return new XenditAdapter();
    case "qris_hmac":
    default:
      return new HmacQrisAdapter();
  }
}
