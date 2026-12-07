package org.gu.fms.server.settings;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SecurityPolicyServiceTest {

    @Test
    void absentOrUnreadableMeansThirtyMinutes() {
        assertEquals(30, SecurityPolicyService.parse(null).idleTimeoutMinutes());
        assertEquals(30, SecurityPolicyService.parse("trente").idleTimeoutMinutes());
    }

    @Test
    void storedValueIsReadAndKeptInRange() {
        assertEquals(15, SecurityPolicyService.parse(" 15 ").idleTimeoutMinutes());
        assertEquals(60, SecurityPolicyService.parse("600").idleTimeoutMinutes());
    }
}
