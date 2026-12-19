package com.warungka.app.utils;

/**
 * Resolves asset filenames, content URIs, file URIs, and remote URLs uniformly for Glide.
 */
public final class ImagePathUtils {

    private ImagePathUtils() {
    }

    public static String resolve(String rawImageUrl) {
        if (rawImageUrl == null || rawImageUrl.trim().isEmpty()) {
            return "file:///android_asset/images/img_tas_mendong.png";
        }
        String trimmed = rawImageUrl.trim();
        if (trimmed.startsWith("content://")
                || trimmed.startsWith("file://")
                || trimmed.startsWith("https://")
                || trimmed.startsWith("http://")) {
            return trimmed;
        }
        return "file:///android_asset/images/" + trimmed;
    }
}
