package org.gu.fms.server.account;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The latest proof of activity of a session: the issue of its token (refresh) or a later activity report. */
class RefreshTokenActivityTest {

    private static final Instant ISSUED = Instant.parse("2026-12-07T08:00:00Z");

    private static RefreshTokenEntity token() {
        return new RefreshTokenEntity(1L, UUID.randomUUID(), "h", ISSUED.plusSeconds(3600), ISSUED.plusSeconds(7200),
                null, null, ISSUED);
    }

    @Test
    void withoutReportTheIssueCounts() {
        assertEquals(ISSUED, token().lastActivity());
    }

    @Test
    void aLaterReportCounts() {
        RefreshTokenEntity t = token();
        t.recordActivity(ISSUED.plusSeconds(600));
        assertEquals(ISSUED.plusSeconds(600), t.lastActivity());
    }

    @Test
    void anOlderReportNeverMovesActivityBack() {
        RefreshTokenEntity t = token();
        t.recordActivity(ISSUED.minusSeconds(60));
        assertEquals(ISSUED, t.lastActivity());
    }
}
