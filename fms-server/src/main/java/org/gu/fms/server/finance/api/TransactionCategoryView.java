package org.gu.fms.server.finance.api;

import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.domain.finance.TransactionNature;

/**
 * @param code   system categories only (stable reference used by the modules)
 * @param used   a transaction uses it: direction and nature are frozen
 */
public record TransactionCategoryView(long id, long version, String code, String name, TransactionDirection direction,
                                      TransactionNature nature, boolean directEntry, boolean requiresVehicle,
                                      boolean system, boolean active, boolean used) {
}
