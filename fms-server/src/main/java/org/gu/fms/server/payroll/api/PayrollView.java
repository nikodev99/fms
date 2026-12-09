package org.gu.fms.server.payroll.api;

import java.util.List;

/**
 * Payroll of a month: its payslips and the totals of those not cancelled, computed by the server.
 *
 * @param firstMonth    first month handled in FMS (first full month after the start date); null without start date
 * @param preparable    payslips can be prepared for this month (from the first month to the current one)
 * @param toPay         net payable of the validated payslips not paid yet
 */
public record PayrollView(String period, String firstMonth, boolean preparable, List<PayslipView> rows,
                          Totals totals, String currency) {

    public record Totals(int drafts, int validated, int paid, int cancelled, long gross, long employeeContributions,
                         long its, long recoveries, long netPayable, long employerCharges, long employerCost,
                         long paidAmount, long toPay) {
    }
}
