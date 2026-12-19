package com.warungka.app.domain;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ShippingCalculatorTest {

    @Test
    public void selfPickupIsAlwaysFree() {
        assertEquals(0.0, ShippingCalculator.calculateFee(5.0, 4000, true), 0.01);
    }

    @Test
    public void calculatesTieredLocalFeeAndWeight() {
        double lightShort = ShippingCalculator.calculateFee(0.5, 500, false);
        double heavyFar = ShippingCalculator.calculateFee(3.2, 3200, false);
        assertTrue(heavyFar > lightShort);
        assertTrue(heavyFar <= ShippingCalculator.MAX_LOCAL_FEE);
    }

    @Test
    public void haversineComputesTasikmalayaDistance() {
        double km = ShippingCalculator.haversineKm(-7.3274, 108.2207, -7.3315, 108.2238);
        assertTrue(km >= 0.4 && km <= 0.8);
    }
}
