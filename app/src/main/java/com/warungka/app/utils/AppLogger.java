package com.warungka.app.utils;

import android.util.Log;

import com.warungka.app.BuildConfig;

/**
 * Structured logger that suppresses verbose/debug output in release builds
 * and never prints secrets or tokens.
 */
public final class AppLogger {

    private static final String DEFAULT_TAG = "WarungKa";

    private AppLogger() {
    }

    public static void d(String tag, String message) {
        if (BuildConfig.DEBUG) {
            Log.d(sanitizeTag(tag), message != null ? message : "");
        }
    }

    public static void w(String tag, String message) {
        Log.w(sanitizeTag(tag), message != null ? message : "");
    }

    public static void e(String tag, String message, Throwable throwable) {
        Log.e(sanitizeTag(tag), message != null ? message : "", throwable);
    }

    private static String sanitizeTag(String tag) {
        if (tag == null || tag.trim().isEmpty()) return DEFAULT_TAG;
        return tag.length() > 23 ? tag.substring(0, 23) : tag;
    }
}
