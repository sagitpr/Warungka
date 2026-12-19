import type { VercelRequest, VercelResponse } from "@vercel/node";
import crypto from "node:crypto";
import { handlePreflight, jsonError, parseJsonBody, requireMethod } from "../_lib/http.js";
import {
  assertShopMember,
  getSupabaseAdmin,
  HttpAuthError,
  requireAuthenticatedUser,
} from "../_lib/supabase.js";

type AllowedBucket = "shop-assets" | "product-images" | "seller-videos" | "video-thumbnails";

interface SignedUploadBody {
  shop_id?: string;
  bucket?: AllowedBucket;
  file_ext?: string;
  content_type?: string;
}

const ALLOWED_BUCKETS = new Set<AllowedBucket>([
  "shop-assets",
  "product-images",
  "seller-videos",
  "video-thumbnails",
]);
const ALLOWED_VIDEO_TYPES = new Set(["video/mp4", "video/quicktime", "video/webm"]);
const ALLOWED_IMAGE_TYPES = new Set(["image/jpeg", "image/png", "image/webp"]);

export default async function handler(req: VercelRequest, res: VercelResponse): Promise<void> {
  if (handlePreflight(req, res)) return;
  if (!requireMethod(req, res, "POST")) return;

  try {
    const user = await requireAuthenticatedUser(req);
    const body = parseJsonBody<SignedUploadBody>(req);

    if (!body.shop_id || !body.bucket) {
      jsonError(res, 400, "shop_id and bucket are required");
      return;
    }
    if (!ALLOWED_BUCKETS.has(body.bucket)) {
      jsonError(res, 400, "Invalid bucket name");
      return;
    }

    const contentType = (body.content_type ?? "").toLowerCase();
    if (body.bucket === "seller-videos" && contentType && !ALLOWED_VIDEO_TYPES.has(contentType)) {
      jsonError(res, 400, "Unsupported video MIME type");
      return;
    }
    if (body.bucket !== "seller-videos" && contentType && !ALLOWED_IMAGE_TYPES.has(contentType)) {
      jsonError(res, 400, "Unsupported image MIME type");
      return;
    }

    await assertShopMember(body.shop_id, user.id, ["owner", "staff"]);

    const defaultExt = body.bucket === "seller-videos" ? "mp4" : "jpg";
    const safeExt = (body.file_ext ?? defaultExt)
      .replace(/[^a-zA-Z0-9]/g, "")
      .toLowerCase()
      .slice(0, 5) || defaultExt;
    const objectPath = `${body.shop_id}/${crypto.randomUUID()}.${safeExt}`;

    const supabase = getSupabaseAdmin();
    const { data, error } = await supabase.storage
      .from(body.bucket)
      .createSignedUploadUrl(objectPath);

    if (error || !data) {
      jsonError(res, 500, "Failed to create signed upload URL", error?.message);
      return;
    }

    const { data: publicUrlData } = supabase.storage.from(body.bucket).getPublicUrl(objectPath);

    res.status(200).json({
      bucket: body.bucket,
      path: objectPath,
      signed_url: data.signedUrl,
      token: data.token,
      public_url: publicUrlData.publicUrl,
    });
  } catch (err) {
    if (err instanceof HttpAuthError) {
      jsonError(res, err.statusCode, err.message);
      return;
    }
    jsonError(res, 500, err instanceof Error ? err.message : "Signed upload URL creation failed");
  }
}
