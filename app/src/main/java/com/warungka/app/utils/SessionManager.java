package com.warungka.app.utils;

import android.content.Context;
import android.content.SharedPreferences;

public class SessionManager {
    private static final String PREF_NAME = "warungka_session";
    private static final String KEY_IS_LOGGED_IN = "is_logged_in";
    private static final String KEY_IS_ONBOARDING_DONE = "is_onboarding_done";
    private static final String KEY_USER_NAME = "user_name";
    private static final String KEY_USER_EMAIL = "user_email";
    private static final String KEY_WALLET_BALANCE = "wallet_balance";
    private static final String KEY_KOIN_KRIYA = "koin_kriya";
    private static final String KEY_AVATAR_URI = "avatar_uri";
    private static final String KEY_USER_BIO = "user_bio";
    private static final String KEY_USER_PHONE = "user_phone";
    private static final String KEY_SALDO_PIN = "saldo_pin";
    private static final String KEY_BIOMETRIC = "biometric_enabled";
    private static final String KEY_NOTIF_ORDER = "notif_order";
    private static final String KEY_NOTIF_PROMO = "notif_promo";
    private static final String KEY_LANGUAGE = "app_language";

    private static final String KEY_TT_VERIFIER = "tt_code_verifier";
    private static final String KEY_TT_ACCESS = "tt_access_token";
    private static final String KEY_TT_REFRESH = "tt_refresh_token";
    private static final String KEY_TT_OPEN_ID = "tt_open_id";
    private static final String KEY_TT_EXPIRES_AT = "tt_expires_at";
    private static final String KEY_TT_NAME = "tt_display_name";
    private static final String KEY_TT_AVATAR = "tt_avatar_url";

    private final Context context;
    private final SharedPreferences pref;
    private final SharedPreferences.Editor editor;

    public SessionManager(Context context) {
        this.context = context.getApplicationContext();
        pref = this.context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        editor = pref.edit();
    }

    public void setLoggedIn(boolean isLoggedIn) {
        editor.putBoolean(KEY_IS_LOGGED_IN, isLoggedIn);
        editor.apply();
    }

    public boolean isLoggedIn() {
        return pref.getBoolean(KEY_IS_LOGGED_IN, false);
    }

    public void setOnboardingDone(boolean isDone) {
        editor.putBoolean(KEY_IS_ONBOARDING_DONE, isDone);
        editor.apply();
    }

    public boolean isOnboardingDone() {
        return pref.getBoolean(KEY_IS_ONBOARDING_DONE, false);
    }

    public void saveUser(String name, String email) {
        editor.putString(KEY_USER_NAME, name);
        editor.putString(KEY_USER_EMAIL, email);
        editor.putBoolean(KEY_IS_LOGGED_IN, true);
        editor.apply();
    }

    public String getUserName() {
        return pref.getString(KEY_USER_NAME, "Pelanggan WarungKa");
    }

    public String getUserEmail() {
        return pref.getString(KEY_USER_EMAIL, "tamu@warungka.app");
    }

    public double getWalletBalance() {
        return Double.longBitsToDouble(pref.getLong(KEY_WALLET_BALANCE, Double.doubleToRawLongBits(250000.0)));
    }

    public void setWalletBalance(double balance) {
        editor.putLong(KEY_WALLET_BALANCE, Double.doubleToRawLongBits(Math.max(0.0, balance)));
        editor.apply();
    }

    public int getKoinKriya() {
        return pref.getInt(KEY_KOIN_KRIYA, 1450);
    }

    public void setKoinKriya(int coins) {
        editor.putInt(KEY_KOIN_KRIYA, Math.max(0, coins));
        editor.apply();
    }

    public String getAvatarUri() { return pref.getString(KEY_AVATAR_URI, null); }
    public void setAvatarUri(String uri) { editor.putString(KEY_AVATAR_URI, uri).apply(); }

    public String getUserBio() { return pref.getString(KEY_USER_BIO, "Pecinta Kriya Nusantara"); }
    public void setUserBio(String bio) { editor.putString(KEY_USER_BIO, bio).apply(); }

    public String getUserPhone() { return pref.getString(KEY_USER_PHONE, "0812-3456-7890"); }
    public void setUserPhone(String phone) { editor.putString(KEY_USER_PHONE, phone).apply(); }

    public void setUserName(String name) { editor.putString(KEY_USER_NAME, name).apply(); }

    public String getSaldoPin() { return SecurePrefs.getString(context, KEY_SALDO_PIN, ""); }
    public void setSaldoPin(String pin) { SecurePrefs.putString(context, KEY_SALDO_PIN, pin); }

    public boolean isBiometricEnabled() { return pref.getBoolean(KEY_BIOMETRIC, false); }
    public void setBiometricEnabled(boolean enabled) { editor.putBoolean(KEY_BIOMETRIC, enabled).apply(); }

    public boolean isNotifOrderEnabled() { return pref.getBoolean(KEY_NOTIF_ORDER, true); }
    public void setNotifOrderEnabled(boolean enabled) { editor.putBoolean(KEY_NOTIF_ORDER, enabled).apply(); }

    public boolean isNotifPromoEnabled() { return pref.getBoolean(KEY_NOTIF_PROMO, true); }
    public void setNotifPromoEnabled(boolean enabled) { editor.putBoolean(KEY_NOTIF_PROMO, enabled).apply(); }

    public String getAppLanguage() { return pref.getString(KEY_LANGUAGE, "Indonesia"); }
    public void setAppLanguage(String lang) { editor.putString(KEY_LANGUAGE, lang).apply(); }

    public String getTikTokCodeVerifier() { return SecurePrefs.getString(context, KEY_TT_VERIFIER, ""); }
    public void setTikTokCodeVerifier(String v) { SecurePrefs.putString(context, KEY_TT_VERIFIER, v); }

    public String getTikTokAccessToken() { return pref.getString(KEY_TT_ACCESS, ""); }
    public String getTikTokRefreshToken() { return pref.getString(KEY_TT_REFRESH, ""); }
    public String getTikTokOpenId() { return pref.getString(KEY_TT_OPEN_ID, ""); }
    public long getTikTokExpiresAt() { return pref.getLong(KEY_TT_EXPIRES_AT, 0L); }
    public String getTikTokDisplayName() { return pref.getString(KEY_TT_NAME, ""); }
    public String getTikTokAvatarUrl() { return pref.getString(KEY_TT_AVATAR, ""); }

    public void saveTikTokTokens(String access, String refresh, String openId, long expiresInSec) {
        long expiresAt = System.currentTimeMillis() + (expiresInSec * 1000L);
        editor.putString(KEY_TT_ACCESS, access);
        editor.putString(KEY_TT_REFRESH, refresh);
        editor.putString(KEY_TT_OPEN_ID, openId);
        editor.putLong(KEY_TT_EXPIRES_AT, expiresAt);
        editor.apply();
    }

    public void saveTikTokProfile(String displayName, String avatarUrl) {
        editor.putString(KEY_TT_NAME, displayName);
        editor.putString(KEY_TT_AVATAR, avatarUrl);
        editor.apply();
    }

    public void clearSession() {
        editor.remove(KEY_IS_LOGGED_IN);
        editor.remove(KEY_USER_NAME);
        editor.remove(KEY_USER_EMAIL);
        editor.apply();
    }
}
