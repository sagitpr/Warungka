package com.warungka.app.domain;

/**
 * Pure Java Haversine distance and local hyperlocal shipping cost calculator.
 */
public final class ShippingCalculator {

    private static final double EARTH_RADIUS_KM = 6371.0;
    public static final double BASE_COURIER_FEE = 8000.0;
    public static final double PER_KM_FEE = 2500.0;
    public static final double MAX_LOCAL_FEE = 45000.0;

    private ShippingCalculator() {
    }

    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        if (Double.isNaN(lat1) || Double.isNaN(lon1) || Double.isNaN(lat2) || Double.isNaN(lon2)) {
            return 0.0;
        }
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2.0) * Math.sin(dLon / 2.0);
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
        double km = EARTH_RADIUS_KM * c;
        return Math.round(km * 10.0) / 10.0;
    }

    public static double calculateFee(double distanceKm, int totalWeightGram, boolean selfPickup) {
        if (selfPickup) return 0.0;
        double safeKm = Math.max(0.1, distanceKm);
        int weightKg = Math.max(1, (int) Math.ceil(Math.max(1, totalWeightGram) / 1000.0));
        double fee = BASE_COURIER_FEE + (Math.ceil(safeKm) * PER_KM_FEE) + ((weightKg - 1) * 4000.0);
        double rounded = Math.ceil(fee / 1000.0) * 1000.0;
        return Math.min(MAX_LOCAL_FEE, Math.max(BASE_COURIER_FEE, rounded));
    }
}
