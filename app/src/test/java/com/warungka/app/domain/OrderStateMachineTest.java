package com.warungka.app.domain;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class OrderStateMachineTest {

    @Test
    public void allowsValidBuyerAndSellerFlow() {
        assertTrue(OrderStateMachine.canTransition(
                OrderStateMachine.STATUS_UNPAID, OrderStateMachine.STATUS_PACKED));
        assertTrue(OrderStateMachine.canTransition(
                OrderStateMachine.STATUS_PACKED, OrderStateMachine.STATUS_SHIPPED));
        assertTrue(OrderStateMachine.canTransition(
                OrderStateMachine.STATUS_SHIPPED, OrderStateMachine.STATUS_TO_REVIEW));
        assertTrue(OrderStateMachine.canTransition(
                OrderStateMachine.STATUS_TO_REVIEW, OrderStateMachine.STATUS_COMPLETED));
    }

    @Test
    public void blocksInvalidTransitions() {
        assertFalse(OrderStateMachine.canTransition(
                OrderStateMachine.STATUS_UNPAID, OrderStateMachine.STATUS_SHIPPED));
        assertFalse(OrderStateMachine.canTransition(
                OrderStateMachine.STATUS_COMPLETED, OrderStateMachine.STATUS_CANCELLED));
        assertFalse(OrderStateMachine.canTransition(
                OrderStateMachine.STATUS_CANCELLED, OrderStateMachine.STATUS_PACKED));
    }

    @Test
    public void stockAndEscrowAndRefundSideEffects() {
        assertTrue(OrderStateMachine.shouldRestoreStockOnTransition(
                OrderStateMachine.STATUS_PACKED, OrderStateMachine.STATUS_CANCELLED));
        assertTrue(OrderStateMachine.shouldRestoreStockOnTransition(
                OrderStateMachine.STATUS_RETURN, OrderStateMachine.STATUS_CANCELLED));
        assertFalse(OrderStateMachine.shouldRefundBuyerWallet(
                OrderStateMachine.STATUS_UNPAID, OrderStateMachine.STATUS_CANCELLED, "QRIS"));
        assertTrue(OrderStateMachine.shouldRefundBuyerWallet(
                OrderStateMachine.STATUS_RETURN, OrderStateMachine.STATUS_CANCELLED, "QRIS"));
        assertTrue(OrderStateMachine.shouldSettleSellerEscrow(
                OrderStateMachine.STATUS_SHIPPED, OrderStateMachine.STATUS_TO_REVIEW));
        assertEquals("Dikemas", OrderStateMachine.getDisplayLabel(OrderStateMachine.STATUS_PACKED));
    }
}
