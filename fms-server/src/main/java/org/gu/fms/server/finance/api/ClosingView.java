package org.gu.fms.server.finance.api;

import org.gu.fms.domain.finance.ClosingStatus;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A closing (figures frozen when it was made).
 *
 * @param canReopen last closing in force of its account: the only one that can be reopened (owner)
 * @param count     notes and coins counted (empty: closing without count)
 */
public record ClosingView(long id, long accountId, String accountName, LocalDate periodStart, LocalDate date,
                          long openingBalance, long inflows, long outflows, long transfersIn, long transfersOut,
                          long expected, long actual, long difference, String explanation, String cashier,
                          Instant closedAt, ClosingStatus status, String reopenReason, Instant reopenedAt,
                          boolean canReopen, java.util.List<CountView> count, String currency) {

    public record CountView(String kind, long value, long quantity, long amount) {
    }
}
