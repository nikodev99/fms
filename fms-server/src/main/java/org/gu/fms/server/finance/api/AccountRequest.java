package org.gu.fms.server.finance.api;

import org.gu.fms.domain.finance.AccountType;
import org.gu.fms.server.platform.crud.VersionedRequest;

import java.time.LocalDate;

/**
 * Body of POST /api/accounts and PUT /api/accounts/{id} (owner). Boxed types only (Jackson 3, see RequestBodiesTest).
 *
 * @param openingBalance real balance at the opening date, minor units; fixed once the account has movements
 */
public record AccountRequest(Long version, String name, AccountType type, Long openingBalance, LocalDate openingDate,
                             Boolean includedInConsolidated, Boolean overdraftAllowed, Boolean active, String notes)
        implements VersionedRequest {
}
