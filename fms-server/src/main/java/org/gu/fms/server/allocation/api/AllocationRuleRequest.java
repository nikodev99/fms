package org.gu.fms.server.allocation.api;

import org.gu.fms.domain.allocation.AllocationBasis;
import org.gu.fms.domain.allocation.AllocationPurpose;
import org.gu.fms.server.platform.crud.VersionedRequest;

import java.math.BigDecimal;

/**
 * Body of POST /api/allocation-rules and PUT /api/allocation-rules/{id}. Rate for a percentage basis, amount (minor
 * units) otherwise; the other one is cleared by the domain. {@code vehicleId}: a provision for that vehicle only
 * (Premium {@code vehicle_provisions}); null: the whole fleet.
 */
public record AllocationRuleRequest(Long version, String name, AllocationPurpose purpose, AllocationBasis basis,
                                    BigDecimal rate, Long amount, Boolean active, String method, Long vehicleId)
        implements VersionedRequest {
}
