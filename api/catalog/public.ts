import type { VercelRequest, VercelResponse } from "@vercel/node";
import { handlePreflight, jsonError, requireMethod } from "../_lib/http.js";
import { getSupabaseAdmin } from "../_lib/supabase.js";

/**
 * Edge-CDN cached public catalog endpoint for Buyer Home & Video Feed.
 * Caches response at Vercel Edge for 60s (s-maxage=60) with 5m stale-while-revalidate
 * to dramatically reduce direct Supabase Postgres load.
 */
export default async function handler(req: VercelRequest, res: VercelResponse): Promise<void> {
  if (handlePreflight(req, res)) return;
  if (!requireMethod(req, res, "GET")) return;

  try {
    const supabase = getSupabaseAdmin();

    const [shopsRes, productsRes, videosRes, vouchersRes] = await Promise.all([
      supabase.from("shops").select("*").eq("is_open", true),
      supabase.from("products").select("*").eq("status", "ACTIVE"),
      supabase
        .from("seller_videos")
        .select("*")
        .eq("status", "PUBLISHED")
        .order("created_at", { ascending: false }),
      supabase
        .from("store_vouchers")
        .select("*")
        .eq("is_active", true)
        .order("created_at", { ascending: false }),
    ]);

    if (shopsRes.error) {
      jsonError(res, 500, "Failed to load shops", shopsRes.error.message);
      return;
    }
    if (productsRes.error) {
      jsonError(res, 500, "Failed to load products", productsRes.error.message);
      return;
    }
    if (videosRes.error) {
      jsonError(res, 500, "Failed to load videos", videosRes.error.message);
      return;
    }

    res.setHeader(
      "Cache-Control",
      "public, max-age=15, s-maxage=60, stale-while-revalidate=300"
    );
    res.status(200).json({
      cached_at: new Date().toISOString(),
      shops: shopsRes.data ?? [],
      products: productsRes.data ?? [],
      videos: videosRes.data ?? [],
      vouchers: vouchersRes.error ? [] : (vouchersRes.data ?? []),
    });
  } catch (err) {
    const msg = err instanceof Error ? err.message : "Failed to load public catalog";
    jsonError(res, 500, msg);
  }
}
