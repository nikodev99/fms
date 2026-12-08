package org.gu.fms.server.finance.api;

import org.gu.fms.domain.finance.TransactionDirection;

import java.time.LocalDate;

/**
 * Body of POST /api/transactions: a direct entry (source MANUAL). There is no PUT: a recorded transaction is reversed.
 *
 * @param amount minor units, always positive (the direction gives the sign)
 */
public record TransactionRequest(LocalDate date, TransactionDirection direction, Long categoryId, Long accountId,
                                 Long amount, Long vehicleId, Long driverId, String label, String reference) {
}
