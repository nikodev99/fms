package org.gu.fms.server.finance.api;

/**
 * Body of POST /api/closings: closes the NEXT period of the account.
 *
 * @param periodEnd   last day of that period, as shown (guards against figures that changed meanwhile)
 * @param actual      balance counted or read, minor units
 * @param explanation required as soon as it differs from the expected balance
 */
public record CloseRequest(Long accountId, java.time.LocalDate periodEnd, Long actual, String explanation) {
}
