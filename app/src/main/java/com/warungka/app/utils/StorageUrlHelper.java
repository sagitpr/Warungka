package com.warungka.app.utils;

import android.text.TextUtils;

import com.warungka.app.BuildConfig;

/**
 * Resolves relative Supabase Storage paths (e.g. shop-assets/..., product-images/...)
 * and full URLs uniformly across Seller and Buyer views.
 */
public final class StorageUrlHelper {

    private StorageUrlHelper() {}

    public static String resolveBucketAsset(String bucket, String pathOrUrl) {
        if (TextUtils.isEmpty(pathOrUrl)) return "";
        String trimmed = pathOrUrl.trim();
        if (trimmed.startsWith("https://")
                || trimmed.startsWith("http://")
                || trimmed.startsWith("content://")
                || trimmed.startsWith("file://")) {
            return trimmed;
        }
        String base = BuildConfig.SUPABASE_URL != null ? BuildConfig.SUPABASE_URL.trim() : "";
        if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        if (base.isEmpty()) return trimmed;

        String cleanPath = trimmed.startsWith("/") ? trimmed.substring(1) : trimmed;
        if (cleanPath.startsWith(bucket + "/")) {
            cleanPath = cleanPath.substring(bucket.length() + 1);
        }
        return base + "/storage/v1/object/public/" + bucket + "/" + cleanPath;
    }

    public static String resolveShopAsset(String pathOrUrl) {
        return resolveBucketAsset("shop-assets", pathOrUrl);
    }
}
