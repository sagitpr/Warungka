package com.warungka.app.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Locale;

/**
 * Pure Java cryptographic helpers for PIN/password hashing and safe member code generation.
 */
public final class SecurityCrypto {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String PREFIX = "sha256:";

    private SecurityCrypto() {
    }

    public static String hashSecret(String secret) {
        if (secret == null || secret.isEmpty()) return "";
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        String saltHex = toHex(salt);
        String digestHex = sha256Hex(saltHex + ":" + secret);
        return PREFIX + saltHex + ":" + digestHex;
    }

    public static boolean verifySecret(String candidate, String stored) {
        if (candidate == null || stored == null || stored.isEmpty()) return false;
        if (stored.startsWith(PREFIX)) {
            String[] parts = stored.split(":");
            if (parts.length != 3) return false;
            String saltHex = parts[1];
            String expectedHex = parts[2];
            String actualHex = sha256Hex(saltHex + ":" + candidate);
            return constantTimeEquals(expectedHex, actualHex);
        }
        // Legacy plaintext migration support
        return constantTimeEquals(stored, candidate);
    }

    public static boolean isHashed(String stored) {
        return stored != null && stored.startsWith(PREFIX) && stored.split(":").length == 3;
    }

    public static String buildMemberCode(String email) {
        String seed = (email == null || email.trim().isEmpty())
                ? "tamu@warungka.app" : email.trim().toLowerCase(Locale.ROOT);
        long value = Integer.toUnsignedLong(sha256Hex(seed).substring(0, 8).hashCode()) % 100_000_000L;
        return String.format(Locale.US, "WRK-%08d", value);
    }

    public static String generatePickupCode(String orderSeed) {
        String seed = orderSeed == null ? String.valueOf(System.nanoTime()) : orderSeed;
        String hex = sha256Hex(seed + ":" + RANDOM.nextInt(99999));
        long num = Integer.toUnsignedLong(hex.substring(0, 6).hashCode()) % 1_000_000L;
        return String.format(Locale.US, "%06d", num);
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return toHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static String toHex(byte[] bytes) {
        char[] hexChars = new char[bytes.length * 2];
        final char[] digits = "0123456789abcdef".toCharArray();
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            hexChars[i * 2] = digits[v >>> 4];
            hexChars[i * 2 + 1] = digits[v & 0x0F];
        }
        return new String(hexChars);
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        byte[] ba = a.getBytes(StandardCharsets.UTF_8);
        byte[] bb = b.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(ba, bb);
    }
}
