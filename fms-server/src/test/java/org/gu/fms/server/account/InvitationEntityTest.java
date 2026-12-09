package org.gu.fms.server.account;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InvitationEntityTest {

    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");
    private static final Instant IN_A_WEEK = NOW.plus(Duration.ofDays(7));

    private static InvitationEntity invitation() {
        return new InvitationEntity(1, "awa@exemple.cg", Role.CASHIER, "h1", 7, IN_A_WEEK, NOW);
    }

    @Test
    void anInvitationIsOpenUntilItExpires() {
        InvitationEntity i = invitation();
        assertTrue(i.isOpen(NOW));
        assertFalse(i.isOpen(IN_A_WEEK), "closed at its expiry instant");
        assertTrue(i.isPending(), "an expired invitation stays pending: it can be resent");
    }

    @Test
    void resendingReopensAnExpiredInvitation() {
        InvitationEntity i = invitation();
        Instant later = IN_A_WEEK.plus(Duration.ofDays(1));
        i.resend("h2", later.plus(Duration.ofDays(7)), later);
        assertTrue(i.isOpen(later));
    }

    @Test
    void acceptedOrCancelledInvitationsAreClosedForGood() {
        InvitationEntity accepted = invitation();
        accepted.accept(9, NOW);
        assertFalse(accepted.isOpen(NOW));
        assertFalse(accepted.isPending());

        InvitationEntity cancelled = invitation();
        cancelled.cancel(NOW);
        assertFalse(cancelled.isOpen(NOW));
        assertFalse(cancelled.isPending());
    }
}
