package com.warungka.app.utils;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import java.io.IOException;
import java.security.GeneralSecurityException;

/**
 * Single encrypted SharedPreferences instance for secrets such as the
 * TikTok PKCE code verifier and the 6-digit saldo PIN.
 */
public final class SecurePrefs {

    private static final String FILE_NAME = "warungka_secure_prefs";
    private static volatile SharedPreferences instance;

    private SecurePrefs() {
    }

    public static SharedPreferences get(Context context) {
        if (instance == null) {
            synchronized (SecurePrefs.class) {
                if (instance == null) {
                    instance = create(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    private static SharedPreferences create(Context context) {
        try {
            MasterKey masterKey = new MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            return EncryptedSharedPreferences.create(
                    context,
                    FILE_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            // Keystore unavailable on this device: fall back to private prefs so the app
            // stays usable instead of crashing on startup.
            return context.getSharedPreferences(FILE_NAME + "_fallback", Context.MODE_PRIVATE);
        }
    }

    /**
     * Reads a secret without ever throwing. Keystore/decrypt failures (corrupt
     * entry, key invalidated by a lock-screen change) must not force-close the app.
     */
    public static String getString(Context context, String key, String defaultValue) {
        try {
            return get(context).getString(key, defaultValue);
        } catch (RuntimeException e) {
            return defaultValue;
        }
    }

    /** Writes a secret without ever throwing. */
    public static void putString(Context context, String key, String value) {
        try {
            get(context).edit().putString(key, value).apply();
        } catch (RuntimeException ignored) {
            // Secret simply is not persisted; the app keeps working.
        }
    }

    public static long getLong(Context context, String key, long defaultValue) {
        try {
            return get(context).getLong(key, defaultValue);
        } catch (RuntimeException e) {
            return defaultValue;
        }
    }

    public static void putLong(Context context, String key, long value) {
        try {
            get(context).edit().putLong(key, value).apply();
        } catch (RuntimeException ignored) {
        }
    }

    public static void remove(Context context, String key) {
        try {
            get(context).edit().remove(key).apply();
        } catch (RuntimeException ignored) {
        }
    }
}
