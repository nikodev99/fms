package org.gu.fms.server.finance.api;

import org.gu.fms.domain.finance.TransactionDirection;

import java.time.LocalDate;

/**
 * Body of POST /api/transactions: a direct entry (source MANUAL). There is no PUT: a recorded transaction is reversed.
 *
 * @param amount minor units, always positive (the direction gives the sign)
 * <p>
 * A direct entry. {@code fundId} (funds, Standard): the fund that pays an outflow — null = the default (the
 * category's), 0 = the owner's; ignored without funds. {@code document}: the document an outflow pays, renewed with
 * it (ADR SaaS-014); null = none.
 */
public record TransactionRequest(LocalDate date, TransactionDirection direction, Long categoryId, Long accountId,
                                 Long amount, Long vehicleId, Long driverId, String label, String reference,
                                 Long fundId, DocumentPayment document) {

    public TransactionRequest(LocalDate date, TransactionDirection direction, Long categoryId, Long accountId,
                              Long amount, Long vehicleId, Long driverId, String label, String reference, Long fundId) {
        this(date, direction, categoryId, accountId, amount, vehicleId, driverId, label, reference, fundId, null);
    }
}
