package com.warungka.app.domain;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PricingCalculatorTest {

    @Test
    public void validatesVoucherEligibility() {
        long now = 1_000_000L;
        assertTrue(PricingCalculator.isVoucherEligible(100_000, 50_000, false, now + 10_000, now));
        assertFalse(PricingCalculator.isVoucherEligible(40_000, 50_000, false, now + 10_000, now));
        assertFalse(PricingCalculator.isVoucherEligible(100_000, 50_000, true, now + 10_000, now));
        assertFalse(PricingCalculator.isVoucherEligible(100_000, 50_000, false, now - 1, now));
    }

    @Test
    public void capsCoinDiscountAndCalculatesGrandTotal() {
        PricingCalculator.CheckoutBreakdown b = PricingCalculator.calculate(
                100_000, 12_000, 20_000, 1000, 1450);
        // After voucher = 80,000; 50% cap = 40,000 = 4000 coins, clamped by MAX_COINS_PER_ORDER (500)
        assertEquals(500, b.coinsUsed);
        assertEquals(5_000.0, b.coinDiscount, 0.01);
        assertEquals(25_000.0, b.totalDiscount, 0.01);
        assertEquals(87_000.0, b.grandTotal, 0.01);
    }

    @Test
    public void preventsNegativeGrandTotalAndComputesDiscountPercent() {
        PricingCalculator.CheckoutBreakdown b = PricingCalculator.calculate(
                20_000, 0, 50_000, 500, 500);
        assertEquals(0.0, b.grandTotal, 0.01);
        assertEquals(20, PricingCalculator.calculateDiscountPercent(80_000, 100_000));
        assertEquals(0, PricingCalculator.calculateDiscountPercent(100_000, 0));
    }
}
