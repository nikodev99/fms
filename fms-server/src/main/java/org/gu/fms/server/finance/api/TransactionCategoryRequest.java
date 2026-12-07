package org.gu.fms.server.finance.api;

import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.domain.finance.TransactionNature;
import org.gu.fms.server.platform.crud.VersionedRequest;

/**
 * Body of POST /api/transaction-categories and PUT /api/transaction-categories/{id}. There is no code and no system
 * flag: system categories are created by FMS only.
 *
 * @param directEntry     proposed in the "new transaction" form (default true)
 * @param requiresVehicle the vehicle is mandatory on the transaction (default false)
 */
public record TransactionCategoryRequest(Long version, String name, TransactionDirection direction,
                                         TransactionNature nature, Boolean directEntry, Boolean requiresVehicle,
                                         Boolean active) implements VersionedRequest {
}
