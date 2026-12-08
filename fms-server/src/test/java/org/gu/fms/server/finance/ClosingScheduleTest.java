package org.gu.fms.server.finance;

import org.gu.fms.domain.finance.ClosingFrequency;
import org.gu.fms.domain.finance.ClosingPeriod;
import org.gu.fms.domain.finance.OperationsSettings;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Periods follow each other from max(start date, account opening) (desktop ADR-005 #3). */
class ClosingScheduleTest {

    private static final LocalDate START = LocalDate.of(2026, 12, 1); // a Tuesday

    @Test
    void nothingBeforeTheStartDateIsChosen() {
        assertNull(ClosingSchedule.next(START, new OperationsSettings(null, ClosingFrequency.DAY), null));
    }

    @Test
    void firstPeriodStartsAtTheStartDateOrTheLaterOpening() {
        OperationsSettings ops = new OperationsSettings(START, ClosingFrequency.WEEK);
        assertEquals(new ClosingPeriod(START, LocalDate.of(2026, 12, 6)), ClosingSchedule.next(START.minusMonths(1), ops, null));
        assertEquals(new ClosingPeriod(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 6)),
                ClosingSchedule.next(LocalDate.of(2026, 12, 3), ops, null));
    }

    @Test
    void nextPeriodFollowsTheLastClosing() {
        OperationsSettings ops = new OperationsSettings(START, ClosingFrequency.MONTH);
        assertEquals(new ClosingPeriod(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31)),
                ClosingSchedule.next(START, ops, LocalDate.of(2026, 12, 31)));
    }

    @Test
    void lateCountsTheEndedPeriodsNotClosed() {
        OperationsSettings ops = new OperationsSettings(START, ClosingFrequency.DAY);
        ClosingPeriod next = ClosingSchedule.next(START, ops, null);
        assertEquals(0, ClosingSchedule.late(next, ops, START));
        assertEquals(7, ClosingSchedule.late(next, ops, LocalDate.of(2026, 12, 8)));
        assertEquals(ClosingSchedule.LATE_CAP, ClosingSchedule.late(next, ops, START.plusYears(3)));
    }
}
