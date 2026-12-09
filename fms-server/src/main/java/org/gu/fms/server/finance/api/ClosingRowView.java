package org.gu.fms.server.finance.api;

import java.time.LocalDate;

/**
 * A line of the closing screen: an active account, its next period to close and its last closing.
 *
 * @param state          NOT_STARTED (start date not chosen), DUE (the period is over or ends today), RUNNING
 * @param periodStart    first day of the next period; null when NOT_STARTED
 * @param figuresTo      last day the figures cover (today while the period runs)
 * @param expected       opening + inflows - outflows + transfers in - transfers out, up to {@code figuresTo}
 * @param late           periods ended before today and not closed (0 = up to date)
 * @param pendingPoints  drivers still to point in the period (up to today): the closing needs them all
 * @param countable      cash account of a currency whose notes and coins are known: a count can be entered
 * @param countRequired  the last closing of this cash account had no count: this one needs it
 * @param denominations  notes then coins of the currency (countable accounts only)
 */
public record ClosingRowView(long accountId, String accountName, String accountType, String state,
                             LocalDate periodStart, LocalDate periodEnd, LocalDate figuresTo, Long opening,
                             Long inflows, Long outflows, Long transfersIn, Long transfersOut, Long expected,
                             int late, int pendingPoints, ClosingView last, boolean countable,
                             boolean countRequired, java.util.List<Denomination> denominations, String currency) {

    public record Denomination(String kind, long value) {
    }
}
