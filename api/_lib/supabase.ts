import { createClient, type SupabaseClient, type User } from "@supabase/supabase-js";
import type { VercelRequest } from "@vercel/node";
import { getEnv } from "./env.js";

let cachedAdmin: SupabaseClient | null = null;

export function getSupabaseAdmin(): SupabaseClient {
  if (!cachedAdmin) {
    const env = getEnv();
    cachedAdmin = createClient(env.supabaseUrl, env.supabaseServiceRoleKey, {
      auth: {
        persistSession: false,
        autoRefreshToken: false,
      },
    });
  }
  return cachedAdmin;
}

export async function requireAuthenticatedUser(req: VercelRequest): Promise<User> {
  const authHeader = req.headers.authorization;
  if (!authHeader || !authHeader.startsWith("Bearer ")) {
    throw new HttpAuthError(401, "Missing Bearer authorization token");
  }
  const token = authHeader.slice("Bearer ".length).trim();
  if (!token) {
    throw new HttpAuthError(401, "Empty Bearer token");
  }
  const supabase = getSupabaseAdmin();
  const { data, error } = await supabase.auth.getUser(token);
  if (error || !data.user) {
    throw new HttpAuthError(401, "Invalid or expired authentication token");
  }
  return data.user;
}

export async function assertShopMember(
  shopId: string,
  userId: string,
  requiredRoles?: Array<"owner" | "staff">
): Promise<"owner" | "staff"> {
  const supabase = getSupabaseAdmin();
  const { data, error } = await supabase
    .from("shop_members")
    .select("role")
    .eq("shop_id", shopId)
    .eq("user_id", userId)
    .maybeSingle();

  if (error || !data) {
    throw new HttpAuthError(403, "User is not a member of this shop");
  }
  const role = data.role as "owner" | "staff";
  if (requiredRoles && !requiredRoles.includes(role)) {
    throw new HttpAuthError(403, `Role '${role}' cannot perform this action`);
  }
  return role;
}

export class HttpAuthError extends Error {
  constructor(public readonly statusCode: number, message: string) {
    super(message);
    this.name = "HttpAuthError";
  }
}
