package org.gu.fms.server.finance.api;

import java.time.LocalDate;
import java.util.List;

/**
 * Body of POST /api/closings: closes the NEXT period of the account.
 *
 * @param periodEnd   last day of that period, as shown (guards against figures that changed meanwhile)
 * @param actual      balance counted or read, minor units
 * @param explanation required as soon as it differs from the expected balance
 * @param count       notes and coins counted (cash accounts only); empty or null = not counted, tolerated once
 */
public record CloseRequest(Long accountId, LocalDate periodEnd, Long actual, String explanation,
                           List<CountLine> count) {

    /** @param kind NOTE or COIN */
    public record CountLine(String kind, Long value, Long quantity) {
    }
}
