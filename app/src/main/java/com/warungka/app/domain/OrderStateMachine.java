package com.warungka.app.domain;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Single source of truth for allowed order status transitions across Buyer and Seller flows.
 */
public final class OrderStateMachine {

    public static final String STATUS_UNPAID = "BELUM_BAYAR";
    public static final String STATUS_PACKED = "DIKEMAS";
    public static final String STATUS_SHIPPED = "DIKIRIM";
    public static final String STATUS_TO_REVIEW = "PENILAIAN";
    public static final String STATUS_COMPLETED = "SELESAI";
    public static final String STATUS_RETURN = "PENGEMBALIAN";
    public static final String STATUS_CANCELLED = "DIBATALKAN";

    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = new HashMap<>();

    static {
        ALLOWED_TRANSITIONS.put(STATUS_UNPAID, setOf(STATUS_PACKED, STATUS_CANCELLED));
        ALLOWED_TRANSITIONS.put(STATUS_PACKED, setOf(STATUS_SHIPPED, STATUS_CANCELLED));
        ALLOWED_TRANSITIONS.put(STATUS_SHIPPED, setOf(STATUS_TO_REVIEW, STATUS_RETURN));
        ALLOWED_TRANSITIONS.put(STATUS_TO_REVIEW, setOf(STATUS_COMPLETED, STATUS_RETURN));
        ALLOWED_TRANSITIONS.put(STATUS_RETURN, setOf(STATUS_CANCELLED, STATUS_COMPLETED));
        ALLOWED_TRANSITIONS.put(STATUS_COMPLETED, Collections.emptySet());
        ALLOWED_TRANSITIONS.put(STATUS_CANCELLED, Collections.emptySet());
    }

    private OrderStateMachine() {
    }

    private static Set<String> setOf(String... states) {
        return Collections.unmodifiableSet(new HashSet<>(Arrays.asList(states)));
    }

    public static boolean canTransition(String fromStatus, String toStatus) {
        if (fromStatus == null || toStatus == null) return false;
        Set<String> allowed = ALLOWED_TRANSITIONS.get(fromStatus);
        return allowed != null && allowed.contains(toStatus);
    }

    public static String getDisplayLabel(String status) {
        if (status == null) return "-";
        switch (status) {
            case STATUS_UNPAID:
                return "Belum Bayar";
            case STATUS_PACKED:
                return "Dikemas";
            case STATUS_SHIPPED:
                return "Dikirim / Siap Diambil";
            case STATUS_TO_REVIEW:
                return "Perlu Penilaian";
            case STATUS_COMPLETED:
                return "Selesai";
            case STATUS_RETURN:
                return "Pengembalian";
            case STATUS_CANCELLED:
                return "Dibatalkan";
            default:
                return status;
        }
    }

    public static boolean shouldRestoreStockOnTransition(String fromStatus, String toStatus) {
        if (!STATUS_CANCELLED.equals(toStatus)) return false;
        return STATUS_UNPAID.equals(fromStatus)
                || STATUS_PACKED.equals(fromStatus)
                || STATUS_RETURN.equals(fromStatus);
    }

    public static boolean shouldRefundBuyerWallet(String fromStatus, String toStatus, String paymentMethod) {
        if (!STATUS_CANCELLED.equals(toStatus)) return false;
        if ("BELUM_BAYAR".equals(fromStatus)) return false;
        // Paid via Saldo or QRIS gets refunded to Saldo WarungKa
        return STATUS_PACKED.equals(fromStatus) || STATUS_RETURN.equals(fromStatus);
    }

    public static boolean shouldSettleSellerEscrow(String fromStatus, String toStatus) {
        if (STATUS_TO_REVIEW.equals(toStatus) && STATUS_SHIPPED.equals(fromStatus)) return true;
        return STATUS_COMPLETED.equals(toStatus) && STATUS_RETURN.equals(fromStatus);
    }

    public static String fromServerStatus(String serverStatus) {
        if (serverStatus == null) return STATUS_UNPAID;
        switch (serverStatus.trim().toUpperCase(java.util.Locale.US)) {
            case "UNPAID":
            case STATUS_UNPAID:
                return STATUS_UNPAID;
            case "PAID":
            case "PACKING":
            case STATUS_PACKED:
                return STATUS_PACKED;
            case "READY_FOR_PICKUP":
            case "SHIPPED":
            case STATUS_SHIPPED:
                return STATUS_SHIPPED;
            case STATUS_TO_REVIEW:
                return STATUS_TO_REVIEW;
            case "COMPLETED":
            case STATUS_COMPLETED:
                return STATUS_COMPLETED;
            case "REFUNDED":
            case STATUS_RETURN:
                return STATUS_RETURN;
            case "CANCELLED":
            case STATUS_CANCELLED:
                return STATUS_CANCELLED;
            default:
                return STATUS_PACKED;
        }
    }
}
