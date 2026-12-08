package org.gu.fms.server.collection.api;

import java.util.List;

/**
 * Driver accounts and what the drivers owe in total.
 *
 * @param debtors drivers whose total due is above zero
 */
public record DriverAccountsView(List<DriverAccountView> rows, long totalDue, int debtors, String currency) {
}
