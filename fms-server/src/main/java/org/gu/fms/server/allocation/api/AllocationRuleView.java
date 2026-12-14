package org.gu.fms.server.allocation.api;

import org.gu.fms.domain.allocation.AllocationBasis;
import org.gu.fms.domain.allocation.AllocationPurpose;

import java.math.BigDecimal;

/**
 * @param advanced  the basis needs the {@code advanced_provisions} feature (Standard and above)
 * @param vehicleId a provision for that vehicle only (Premium); null: the whole fleet
 */
public record AllocationRuleView(long id, long version, String name, AllocationPurpose purpose, AllocationBasis basis,
                                 BigDecimal rate, Long amount, boolean active, String method, boolean advanced,
                                 Long vehicleId) {
}