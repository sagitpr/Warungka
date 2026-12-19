import type { VercelRequest, VercelResponse } from "@vercel/node";
import { handlePreflight, jsonError, parseJsonBody, requireMethod } from "../_lib/http.js";
import { getSupabaseAdmin, HttpAuthError, requireAuthenticatedUser } from "../_lib/supabase.js";

interface CreateShopBody {
  name?: string;
  category?: string;
  address?: string;
}

export default async function handler(req: VercelRequest, res: VercelResponse): Promise<void> {
  if (handlePreflight(req, res)) return;
  if (!requireMethod(req, res, "POST")) return;

  try {
    const user = await requireAuthenticatedUser(req);
    const body = parseJsonBody<CreateShopBody>(req);

    const shopName = (body.name ?? "").trim();
    if (shopName.length < 2) {
      jsonError(res, 400, "Nama toko minimal 2 karakter");
      return;
    }

    const category = (body.category ?? "Kriya Lokal").trim() || "Kriya Lokal";
    const address = (body.address ?? "Tasikmalaya").trim() || "Tasikmalaya";
    const admin = getSupabaseAdmin();

    // 1. Insert shop
    const { data: shop, error: shopErr } = await admin
      .from("shops")
      .insert({
        name: shopName,
        category,
        address,
        is_open: true,
      })
      .select("*")
      .single();

    if (shopErr || !shop) {
      jsonError(res, 500, shopErr?.message ?? "Gagal membuat toko di database");
      return;
    }

    // 2. Insert shop_members (owner); rollback shop if this fails
    const { error: memberErr } = await admin.from("shop_members").insert({
      shop_id: shop.id,
      user_id: user.id,
      role: "owner",
    });

    if (memberErr) {
      await admin.from("shops").delete().eq("id", shop.id);
      jsonError(res, 500, "Gagal mendaftarkan pemilik toko: " + memberErr.message);
      return;
    }

    // 3. Initialize wallet_accounts atomically (best-effort)
    await admin
      .from("wallet_accounts")
      .upsert(
        {
          shop_id: shop.id,
          available_idr: 0,
          pending_idr: 0,
        },
        { onConflict: "shop_id" }
      );

    res.status(201).json({
      shop,
      member: {
        shop_id: shop.id,
        user_id: user.id,
        role: "owner",
      },
    });
  } catch (err) {
    if (err instanceof HttpAuthError) {
      jsonError(res, err.statusCode, err.message);
      return;
    }
    const msg = err instanceof Error ? err.message : "Internal server error";
    jsonError(res, 500, msg);
  }
}
