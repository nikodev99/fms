package org.gu.fms.server.account;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmailCodeEntityTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
    private static final int MAX = 5;

    private static EmailCodeEntity code() {
        return new EmailCodeEntity(7L, EmailCodes.Purpose.LOGIN, "h1", NOW.plus(Duration.ofMinutes(10)), NOW);
    }

    @Test
    void theLastAllowedWrongEntryClosesTheCode() {
        EmailCodeEntity c = code();
        for (int left = MAX - 1; left >= 1; left--) {
            assertEquals(left, c.recordWrongAttempt(NOW, MAX));
            assertTrue(c.isUsable(NOW, MAX));
        }
        assertEquals(0, c.recordWrongAttempt(NOW, MAX));
        assertFalse(c.isUsable(NOW, MAX));
        assertNotNull(c.getConsumedAt());
    }

    @Test
    void expiredOrConsumedCodeIsUnusable() {
        EmailCodeEntity c = code();
        assertFalse(c.isUsable(NOW.plus(Duration.ofMinutes(10)), MAX), "expiry instant is excluded");
        c.consume(NOW);
        assertFalse(c.isUsable(NOW, MAX));
    }

    @Test
    void resendGivesANewCodeAndForgetsTheWrongEntries() {
        EmailCodeEntity c = code();
        c.recordWrongAttempt(NOW, MAX);
        c.recordWrongAttempt(NOW, MAX);
        Instant later = NOW.plusSeconds(61);
        c.resend("h2", later.plus(Duration.ofMinutes(10)), later);
        assertEquals("h2", c.getCodeHash());
        assertEquals(0, c.getAttempts());
        assertEquals(2, c.getSends());
        assertEquals(later, c.getLastSentAt());
    }
}
