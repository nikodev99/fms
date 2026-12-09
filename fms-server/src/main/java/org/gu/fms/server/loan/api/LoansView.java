package org.gu.fms.server.loan.api;

import java.util.List;

/**
 * Loans and their totals (active loans only), computed by the server.
 *
 * @param dueSoon  instalments due within the alert delay (Settings › Fleet), overdue ones excluded
 */
public record LoansView(List<LoanView> rows, int active, long outstanding, int overdueCount, long overdueAmount,
                        int dueSoonCount, long dueSoonAmount, long alertDays, String currency) {
}
