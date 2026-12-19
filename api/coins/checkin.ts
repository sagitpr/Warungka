import type { VercelRequest, VercelResponse } from "@vercel/node";
import { handlePreflight, jsonError, requireMethod } from "../_lib/http.js";
import { getSupabaseAdmin, HttpAuthError, requireAuthenticatedUser } from "../_lib/supabase.js";

const DAILY_CHECKIN_REWARD = 50;

export default async function handler(req: VercelRequest, res: VercelResponse): Promise<void> {
  if (handlePreflight(req, res)) return;
  if (!requireMethod(req, res, "POST")) return;

  try {
    const user = await requireAuthenticatedUser(req);
    const supabase = getSupabaseAdmin();

    const { data, error } = await supabase.rpc("daily_checkin_coins_atomic", {
      p_user_id: user.id,
      p_reward: DAILY_CHECKIN_REWARD,
    });

    if (error) {
      jsonError(res, 500, "Gagal memproses check-in harian", error.message);
      return;
    }

    res.status(200).json({ ok: true, ...(data as Record<string, unknown>) });
  } catch (err) {
    if (err instanceof HttpAuthError) {
      jsonError(res, err.statusCode, err.message);
      return;
    }
    jsonError(res, 500, err instanceof Error ? err.message : "Daily check-in failed");
  }
}
