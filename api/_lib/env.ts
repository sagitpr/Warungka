export interface ServerEnv {
  supabaseUrl: string;
  supabaseServiceRoleKey: string;
  defaultPaymentProvider: string;
  providerBaseUrl: string;
  providerApiKey: string;
  allowedOrigin: string;
}

export function getEnv(): ServerEnv {
  const supabaseUrl = process.env.SUPABASE_URL?.trim() ?? "";
  const supabaseServiceRoleKey = process.env.SUPABASE_SERVICE_ROLE_KEY?.trim() ?? "";
  if (!supabaseUrl || !supabaseServiceRoleKey) {
    throw new Error("Missing required SUPABASE_URL or SUPABASE_SERVICE_ROLE_KEY environment variable.");
  }
  return {
    supabaseUrl,
    supabaseServiceRoleKey,
    defaultPaymentProvider: (process.env.DEFAULT_PAYMENT_PROVIDER?.trim() || "qris_hmac").toLowerCase(),
    providerBaseUrl: process.env.PAYMENT_PROVIDER_BASE_URL?.trim() ?? "",
    providerApiKey: process.env.PAYMENT_PROVIDER_API_KEY?.trim() ?? "",
    allowedOrigin: process.env.ALLOWED_ORIGIN?.trim() || "*",
  };
}

export function getWebhookSecret(provider: string): string {
  const normalized = provider.toUpperCase().replace(/[^A-Z0-9]/g, "_");
  return process.env[`PAYMENT_WEBHOOK_SECRET_${normalized}`]?.trim() ?? "";
}
