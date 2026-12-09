package org.gu.fms.server.loan.api;

import java.time.LocalDate;

public record InstalmentPaymentRequest(Long accountId, LocalDate date, String reference) {
}
