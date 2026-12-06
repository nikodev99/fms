package org.gu.fms.server.billing;

import com.globalunderscore.subscription.core.model.BillingCycle;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BillingPreferenceEntityTest {

    private static final Instant T1 = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant T2 = Instant.parse("2026-12-04T10:00:00Z");

    @Test
    void sameTermsKeepTheOriginalConsent() {
        BillingPreferenceEntity p = new BillingPreferenceEntity(1);
        p.consentToAutoRenew("STANDARD", BillingCycle.MONTHLY, PaymentMethod.MTN_MOMO, "+242 06 111 11 11", 10, T1);
        p.consentToAutoRenew("STANDARD", BillingCycle.MONTHLY, PaymentMethod.MTN_MOMO, "+242 06 111 11 11", 11, T2);
        assertEquals(T1, p.getConsentedAt());
        assertEquals(Long.valueOf(10), p.getConsentedBy());
    }

    @Test
    void newTermsAreANewConsent() {
        BillingPreferenceEntity p = new BillingPreferenceEntity(1);
        p.consentToAutoRenew("STANDARD", BillingCycle.MONTHLY, PaymentMethod.MTN_MOMO, "+242 06 111 11 11", 10, T1);
        p.consentToAutoRenew("STANDARD", BillingCycle.ANNUAL, PaymentMethod.MTN_MOMO, "+242 06 111 11 11", 11, T2);
        assertEquals(T2, p.getConsentedAt());
        assertEquals(Long.valueOf(11), p.getConsentedBy());
        assertEquals(BillingCycle.ANNUAL, p.getBillingCycle());
    }

    @Test
    void consentAgainAfterWithdrawalIsANewConsent() {
        BillingPreferenceEntity p = new BillingPreferenceEntity(1);
        p.consentToAutoRenew("STANDARD", BillingCycle.MONTHLY, PaymentMethod.CARD, null, 10, T1);
        p.withdrawAutoRenew(T1);
        assertFalse(p.isAutoRenew());
        assertNull(p.getPlanCode());
        assertNull(p.getConsentedAt());
        p.consentToAutoRenew("STANDARD", BillingCycle.MONTHLY, PaymentMethod.CARD, null, 10, T2);
        assertTrue(p.isAutoRenew());
        assertEquals(T2, p.getConsentedAt());
    }
}
