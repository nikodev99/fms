package org.gu.fms.server.finance.api;

import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.domain.finance.TransactionNature;
import org.gu.fms.domain.finance.TransactionSource;

import java.time.Instant;
import java.time.LocalDate;

/**
 * An entry of the cash ledger with the names beside its ids.
 *
 * @param reversalRefusal message key explaining why it cannot be reversed from the Transactions screen (collection:
 *                        credit note; closing difference: reopening…), or null when it can
 */
public record TransactionView(long id, LocalDate date, Instant recordedAt, TransactionDirection direction,
                              long categoryId, String categoryName, TransactionNature nature, long accountId,
                              String accountName, long amount, Long vehicleId, String registration, Long driverId,
                              String driverName, String label, String reference, TransactionSource source,
                              Long sourceId, Long reversalOfId, Long reversedById, String userName,
                              String reversalRefusal, String currency) {
}
