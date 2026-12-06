package org.gu.fms.server.account;


import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class UserAccountEntityTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");

    private static UserAccountEntity user() {
        return UserAccountEntity.verified("jean@exemple.cg", "Jean", "+242 06 000 00 00", "hash", NOW);
    }

    @Test
    void failedLoginsAreCountedAndResetByASuccessfulLogin() {
        UserAccountEntity u = user();
        assertEquals(1, u.recordFailedLogin(NOW));
        assertEquals(2, u.recordFailedLogin(NOW));
        u.lockUntil(NOW.plus(Duration.ofMinutes(1)));
        assertTrue(u.isLocked(NOW));
        assertFalse(u.isLocked(NOW.plus(Duration.ofMinutes(1))), "a lock ends at its end instant");

        u.recordLogin(NOW.plusSeconds(90));
        assertEquals(0, u.getFailedLogins());
        assertNull(u.getLockedUntil());
        assertEquals(NOW.plusSeconds(90), u.getLastLoginAt());
    }

    @Test
    void newPasswordClearsTheLock() {
        UserAccountEntity u = user();
        u.recordFailedLogin(NOW);
        u.lockUntil(NOW.plus(Duration.ofMinutes(30)));
        u.changePassword("new-hash", NOW);
        assertEquals("new-hash", u.getPasswordHash());
        assertEquals(0, u.getFailedLogins());
        assertFalse(u.isLocked(NOW));
    }

    @Test
    void verifiedAccountIsActiveWithoutTwoFactor() {
        UserAccountEntity u = user();
        assertTrue(u.isActive());
        assertFalse(u.isTwoFactorEnabled());
        u.setTwoFactor(true, NOW);
        assertTrue(u.isTwoFactorEnabled());
    }

    @Test
    void toStringNeverShowsTheHash() {
        assertFalse(user().toString().contains("hash"));
    }
}
