package org.gu.fms.server.payroll.api;

import java.time.LocalDate;

/** Salary advance paid to a driver, or an advance repaid by him in cash. */
public record AdvanceRequest(Long driverId, Long accountId, LocalDate date, Long amount, String label) {
}
