package org.gu.fms.server.finance;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** "Never negative at the end of any day from the entry on" (desktop Ledger.checkBalance), values worked by hand. */
class BalanceGuardTest {

    private static final LocalDate D1 = LocalDate.of(2026, 12, 1);

    private static long[] day(LocalDate d, long total) {
        return new long[] {d.toEpochDay(), total};
    }

    @Test
    void withoutLaterMovementTheBalanceOfTheDayBeforeCounts() {
        assertEquals(10_000, BalanceGuard.lowestFrom(10_000, D1, List.of()));
        assertTrue(BalanceGuard.allows(10_000, -10_000, false));
        assertFalse(BalanceGuard.allows(10_000, -10_001, false));
    }

    @Test
    void aLaterOutflowLowersWhatCanBeSpentToday() {
        // 10 000 on the 30th; +5 000 on the 1st; -12 000 on the 3rd → ends of day: 15 000, 15 000, 3 000
        long lowest = BalanceGuard.lowestFrom(10_000, D1, List.of(day(D1, 5_000), day(D1.plusDays(2), -12_000)));
        assertEquals(3_000, lowest);
        assertFalse(BalanceGuard.allows(lowest, -4_000, false));
        assertTrue(BalanceGuard.allows(lowest, -3_000, false));
    }

    @Test
    void movementsOnlyAfterTheDayStillCountTheDayItself() {
        // nothing on the 1st (balance 2 000), +8 000 on the 2nd: an outflow dated the 1st sees 2 000
        assertEquals(2_000, BalanceGuard.lowestFrom(2_000, D1, List.of(day(D1.plusDays(1), 8_000))));
    }

    @Test
    void inflowsAndOverdraftsAreNeverRefused() {
        assertTrue(BalanceGuard.allows(-500, 100, false));
        assertTrue(BalanceGuard.allows(0, -1_000_000, true));
    }
}
