package com.warungka.app.domain;

import java.util.regex.Pattern;

/**
 * Shared validation helpers for UI forms and seller/buyer mutations.
 */
public final class InputValidator {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("^[0-9+\\-\\s]{8,16}$");
    private static final Pattern PIN_PATTERN =
            Pattern.compile("^[0-9]{6}$");
    private static final Pattern VOUCHER_CODE_PATTERN =
            Pattern.compile("^[A-Z0-9_-]{3,20}$");

    private InputValidator() {
    }

    public static boolean isValidEmailOrPhone(String value) {
        if (value == null) return false;
        String trimmed = value.trim();
        return EMAIL_PATTERN.matcher(trimmed).matches() || PHONE_PATTERN.matcher(trimmed).matches();
    }

    public static boolean isValidPassword(String password) {
        return password != null && password.trim().length() >= 6;
    }

    public static boolean isValidPin(String pin) {
        return pin != null && PIN_PATTERN.matcher(pin.trim()).matches();
    }

    public static boolean isValidVoucherCode(String code) {
        return code != null && VOUCHER_CODE_PATTERN.matcher(code.trim().toUpperCase()).matches();
    }

    public static boolean isValidPrice(double price) {
        return !Double.isNaN(price) && !Double.isInfinite(price) && price >= 100.0 && price <= 1_000_000_000.0;
    }

    public static boolean isValidStock(int stock) {
        return stock >= 0 && stock <= 100_000;
    }

    public static double parseDoubleSafe(String raw, double fallback) {
        if (raw == null) return fallback;
        String cleaned = raw.trim().replace(".", "").replace(",", ".");
        if (cleaned.isEmpty()) return fallback;
        try {
            double val = Double.parseDouble(cleaned);
            return (Double.isNaN(val) || Double.isInfinite(val)) ? fallback : val;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public static int parseIntSafe(String raw, int fallback) {
        if (raw == null) return fallback;
        String cleaned = raw.trim().replace(".", "").replace(",", "");
        if (cleaned.isEmpty()) return fallback;
        try {
            return Integer.parseInt(cleaned);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
