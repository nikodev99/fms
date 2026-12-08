package org.gu.fms.server.finance.api;

import org.gu.fms.domain.finance.AccountType;

import java.time.LocalDate;

/**
 * A treasury account and its balance (opening balance + ledger, computed by the server).
 *
 * @param hasMovements  opening balance, opening date and type are then fixed
 * @param lockedThrough last day locked by a closing, or null
 */
public record AccountView(long id, long version, String name, AccountType type, long openingBalance,
                          LocalDate openingDate, boolean includedInConsolidated, boolean overdraftAllowed, boolean active,
                          String notes, long balance, boolean hasMovements, LocalDate lockedThrough, String currency) {
}
