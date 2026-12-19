package com.warungka.app.domain;

/**
 * Pure Java pricing, voucher, and coin calculation logic.
 */
public final class PricingCalculator {

    public static final double COIN_VALUE_IDR = 10.0;
    public static final int MAX_COINS_PER_ORDER = 500;
    public static final double MAX_COIN_SUBTOTAL_RATIO = 0.5;

    private PricingCalculator() {
    }

    public static final class CheckoutBreakdown {
        public final double subtotal;
        public final double shippingCost;
        public final double voucherDiscount;
        public final int coinsUsed;
        public final double coinDiscount;
        public final double totalDiscount;
        public final double grandTotal;

        public CheckoutBreakdown(double subtotal, double shippingCost, double voucherDiscount,
                                 int coinsUsed, double coinDiscount, double totalDiscount,
                                 double grandTotal) {
            this.subtotal = subtotal;
            this.shippingCost = shippingCost;
            this.voucherDiscount = voucherDiscount;
            this.coinsUsed = coinsUsed;
            this.coinDiscount = coinDiscount;
            this.totalDiscount = totalDiscount;
            this.grandTotal = grandTotal;
        }
    }

    public static boolean isVoucherEligible(double subtotal, double minSpend, boolean isUsed, long expiresAtMillis, long nowMillis) {
        if (isUsed) return false;
        if (expiresAtMillis > 0 && nowMillis > expiresAtMillis) return false;
        return subtotal >= Math.max(0.0, minSpend);
    }

    public static int calculateMaxUsableCoins(double subtotalAfterVoucher, int availableCoins) {
        if (availableCoins <= 0 || subtotalAfterVoucher <= 0) return 0;
        double maxCoinValue = subtotalAfterVoucher * MAX_COIN_SUBTOTAL_RATIO;
        int capBySubtotal = (int) Math.floor(maxCoinValue / COIN_VALUE_IDR);
        return Math.max(0, Math.min(availableCoins, Math.min(MAX_COINS_PER_ORDER, capBySubtotal)));
    }

    public static CheckoutBreakdown calculate(double subtotal, double shippingCost,
                                              double rawVoucherDiscount, int requestedCoins,
                                              int availableCoins) {
        double safeSubtotal = Math.max(0.0, subtotal);
        double safeShipping = Math.max(0.0, shippingCost);
        double safeVoucher = Math.min(safeSubtotal + safeShipping, Math.max(0.0, rawVoucherDiscount));

        double afterVoucher = Math.max(0.0, safeSubtotal - safeVoucher);
        int maxCoins = calculateMaxUsableCoins(afterVoucher, availableCoins);
        int coinsUsed = Math.max(0, Math.min(requestedCoins, maxCoins));
        double coinDiscount = coinsUsed * COIN_VALUE_IDR;

        double totalDiscount = Math.min(safeSubtotal + safeShipping, safeVoucher + coinDiscount);
        double grandTotal = Math.max(0.0, safeSubtotal + safeShipping - totalDiscount);

        return new CheckoutBreakdown(safeSubtotal, safeShipping, safeVoucher,
                coinsUsed, coinDiscount, totalDiscount, grandTotal);
    }

    public static int calculateDiscountPercent(double price, double originalPrice) {
        if (originalPrice <= 0 || price >= originalPrice) return 0;
        return (int) Math.round((1.0 - (price / originalPrice)) * 100.0);
    }
}
