package org.gu.fms.server.main.api;

import java.time.LocalDate;

/**
 * Body of POST /api/maintenance/events/{id}/payments: an outflow "Maintenance and repairs" linked to the
 * intervention, at most what remains to pay.
 *
 * @param amount minor units
 */
public record PaymentRequest(Long accountId, LocalDate date, Long amount, String reference) {
}
