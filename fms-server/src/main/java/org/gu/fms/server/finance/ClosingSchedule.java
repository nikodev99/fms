package org.gu.fms.server.finance;

import org.gu.fms.domain.finance.ClosingPeriod;
import org.gu.fms.domain.finance.OperationsSettings;

import java.time.LocalDate;

/**
 * Sequence of the closing periods of an account (desktop ClosingService): they follow each other without a gap from
 * max(start date, account opening); a period is closable the day it ends or later.
 */
final class ClosingSchedule {

    /** Beyond this, the delay shows "365+": no need to count further. */
    static final int LATE_CAP = 365;

    private ClosingSchedule() {
    }

    /** Next period to close; null while the start date is not chosen. */
    static ClosingPeriod next(LocalDate accountOpening, OperationsSettings ops, LocalDate lastClosedEnd) {
        if (!ops.started()) {
            return null;
        }
        LocalDate start = accountOpening != null && accountOpening.isAfter(ops.startDate()) ? accountOpening
                : ops.startDate();
        return ClosingPeriod.next(start, lastClosedEnd, ops.frequency());
    }

    /** Periods ended before today and not closed yet (0 = up to date). */
    static int late(ClosingPeriod next, OperationsSettings ops, LocalDate today) {
        int count = 0;
        ClosingPeriod p = next;
        while (p.end().isBefore(today) && count < LATE_CAP) {
            count++;
            p = ClosingPeriod.next(p.start(), p.end(), ops.frequency());
        }
        return count;
    }
}
