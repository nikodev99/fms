package org.gu.fms.server.loan.api;

import org.gu.fms.domain.loan.LoanFrequency;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * A loan and its terms.
 *
 * @param annualRate     nominal annual rate in percent (0 for an interest-free loan)
 * @param bankInstalment instalment given by the bank, insurance included, only when it differs from the calculation:
 *                       it prevails and the real rate is recomputed
 * @param upfrontFees    fees and insurance withheld by the bank at disbursement (0 or null: none); the account receives
 *                       principal − fees, the instalments never carry them
 * @param disbursementAccountId account that received the funds; null when the bank paid the supplier directly, or for
 *                       a loan disbursed before the start date (already in the opening balances)
 */
public record LoanRequest(Long version, String lender, String reference, String purpose, Long principal,
                          BigDecimal annualRate, Integer termCount, LoanFrequency frequency, LocalDate firstDueDate,
                          Long insurancePerInstalment, Long bankInstalment, Long upfrontFees,
                          LocalDate disbursementDate,
                          Long disbursementAccountId, String notes, List<Long> vehicleIds) {
}
