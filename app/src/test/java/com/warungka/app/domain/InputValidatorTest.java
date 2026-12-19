package com.warungka.app.domain;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class InputValidatorTest {

    @Test
    public void validatesEmailsPhonesPinsAndVouchers() {
        assertTrue(InputValidator.isValidEmailOrPhone("sobat@warungka.app"));
        assertTrue(InputValidator.isValidEmailOrPhone("0812-3456-7890"));
        assertFalse(InputValidator.isValidEmailOrPhone("abc"));
        assertTrue(InputValidator.isValidPin("123456"));
        assertFalse(InputValidator.isValidPin("12a456"));
        assertTrue(InputValidator.isValidVoucherCode("KRIYA20"));
        assertFalse(InputValidator.isValidVoucherCode("a"));
    }

    @Test
    public void parsesNumericStringsSafely() {
        assertEquals(125000.0, InputValidator.parseDoubleSafe("125.000", -1), 0.01);
        assertEquals(-1.0, InputValidator.parseDoubleSafe("abc", -1), 0.01);
        assertEquals(25, InputValidator.parseIntSafe("25", -1));
        assertEquals(-1, InputValidator.parseIntSafe("", -1));
        assertTrue(InputValidator.isValidPrice(15000));
        assertFalse(InputValidator.isValidPrice(0));
        assertTrue(InputValidator.isValidStock(0));
        assertFalse(InputValidator.isValidStock(-5));
    }
}
