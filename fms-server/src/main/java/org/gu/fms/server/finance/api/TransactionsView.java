package org.gu.fms.server.finance.api;

import java.util.List;

/**
 * Entries of a period and their totals, internal transfers excluded (they are neither receipts nor expenses).
 *
 * @param net inflows - outflows: net cash flow of the period (instructions §18)
 */
public record TransactionsView(List<TransactionView> rows, long inflows, long outflows, long net, String currency) {
}
