package org.gu.fms.server.finance;

import java.time.LocalDate;
import java.util.List;

/**
 * "Never negative at the end of any day from the entry on" (desktop Ledger.checkBalance): an outflow dated yesterday
 * must not make today's balance negative. Pure arithmetic on what the ledger already holds.
 */
final class BalanceGuard {

    private BalanceGuard() {
    }

    /**
     * Lowest end-of-day balance from {@code from} (included) on, before the new movement.
     *
     * @param balanceBeforeFrom opening balance + movements up to the day before {@code from}
     * @param dailyFrom         [epoch day, signed total] of each day with movements from {@code from} on, in order
     */
    static long lowestFrom(long balanceBeforeFrom, LocalDate from, List<long[]> dailyFrom) {
        long running = balanceBeforeFrom;
        // end of the day "from": the day before's balance if nothing moved that day yet
        long lowest = dailyFrom.isEmpty() || dailyFrom.get(0)[0] != from.toEpochDay() ? running : Long.MAX_VALUE;
        for (long[] day : dailyFrom) {
            running += day[1];
            lowest = Math.min(lowest, running);
        }
        return lowest;
    }

    /** Can {@code delta} be added from {@code from} on without any end-of-day balance going below zero? */
    static boolean allows(long lowest, long delta, boolean overdraftAllowed) {
        return delta >= 0 || overdraftAllowed || lowest + delta >= 0;
    }
}
