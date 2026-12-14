package org.gu.fms.server.loan.api;

import org.gu.fms.domain.loan.LoanFrequency;
import org.gu.fms.domain.loan.LoanStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * A loan with its figures, computed by the server (minor units of {@code currency}).
 *
 * @param annuity          constant instalment without insurance
 * @param upfrontFees      fees and insurance withheld at disbursement; {@code received} = principal − upfrontFees
 * @param impliedRate      real annual rate (percent) when the bank's instalment prevails; null otherwise
 * @param outstanding      principal still owed (after the instalments paid or settled before the start)
 * @param termsLocked      an instalment is paid or settled: the terms do not change any more
 * @param settleable       instalments due before the start date and still due (opening entry possible)
 * @param instalments      the schedule (detail only; empty in the list)
 */
public record LoanView(Long id, long version, String lender, String reference, String purpose, String label,
                       long principal, BigDecimal annualRate, int termCount, LoanFrequency frequency,
                       LocalDate firstDueDate, long insurancePerInstalment, Long bankInstalment,
                       long upfrontFees, long received, LocalDate disbursementDate, Long disbursementAccountId, String disbursementAccountName,
                       Long disbursementTransactionId, Long feesTransactionId, LoanStatus status, String cancelReason, String notes,
                       List<Long> vehicleIds, List<String> registrations, long annuity, long instalmentTotal,
                       BigDecimal impliedRate, long totalInterest, long totalInsurance, int paidCount,
                       int settledCount, int dueCount, int overdueCount, long overdueAmount, long outstanding,
                       InstalmentView nextDue, boolean termsLocked, int settleable, List<InstalmentView> instalments,
                       String currency) {
}
