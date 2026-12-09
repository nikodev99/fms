package org.gu.fms.server.payroll.api;

import org.gu.fms.domain.driver.PayScheme;
import org.gu.fms.domain.payroll.PayslipStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * A payslip with every figure computed by the server (minor units of {@code currency}).
 *
 * @param maxAdvance       for a draft: the largest advance recovery proposed (a recovery can only be lowered)
 * @param debts            what the driver owes today (driver account), for the recoveries
 * @param warnings         message keys of the calculation (ITS scale missing, negative net…)
 * @param changeRefusal    message key: why the payslip cannot be changed anymore; null for a draft
 */
public record PayslipView(Long id, long version, String period, Long driverId, String driverName, PayScheme payScheme,
                          Integer commissionBp, Long fixedSalary, long collectionsBase, long fixedPart,
                          long commission, long adjustment, String adjustmentReason, long gross,
                          long employeeContributions, long its, BigDecimal itsParts, long netBeforeRecoveries,
                          long advanceRecovered, long shortageRecovered, long otherDebtRecovered, String recoveryNote,
                          long netPayable, long employerCharges, long employerCost, PayslipStatus status,
                          String validatedBy, Instant validatedAt, LocalDate paidDate, Long accountId,
                          String accountName, String paymentReference, Long transactionId, String cancelReason,
                          List<PayslipLineView> lines, Long maxAdvance, Long maxShortage, Long maxOtherDebt,
                          DebtsView debts, List<String> warnings, String currency) {

    /** What the driver owes today, per rubric (positive = owed to the business). */
    public record DebtsView(long shortage, long advance, long otherDebt) {
    }
}
