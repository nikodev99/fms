package org.gu.fms.server.loan.api;

import java.time.LocalDate;

/**
 * Payment of an instalment. {@code fromOwner}: paid by the owner's fund instead of the loan's (funds, Standard);
 * ignored without them.
 */
public record InstalmentPaymentRequest(Long accountId, LocalDate date, String reference, Boolean fromOwner) {
}
