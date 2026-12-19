package com.warungka.app.domain;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SecurityCryptoTest {

    @Test
    public void hashesAndVerifiesSecretsWithSalt() {
        String h1 = SecurityCrypto.hashSecret("123456");
        String h2 = SecurityCrypto.hashSecret("123456");
        assertTrue(SecurityCrypto.isHashed(h1));
        assertFalse(h1.equals(h2)); // salted random output
        assertTrue(SecurityCrypto.verifySecret("123456", h1));
        assertFalse(SecurityCrypto.verifySecret("654321", h1));
    }

    @Test
    public void generatesSafeMemberAndPickupCodes() {
        String member = SecurityCrypto.buildMemberCode("sobat@warungka.app");
        assertTrue(member.matches("^WRK-[0-9]{8}$"));
        assertEquals(member, SecurityCrypto.buildMemberCode("SOBAT@WARUNGKA.APP"));

        String pickup = SecurityCrypto.generatePickupCode("ord-123");
        assertTrue(pickup.matches("^[0-9]{6}$"));
    }
}
