package org.gu.fms.server.payroll.api;

import java.time.LocalDate;

/** Payment made outside the application (cash, transfer, Mobile Money app), recorded as an outflow of an account. */
public record SalaryPaymentRequest(Long accountId, LocalDate date, String reference) {
}
