package org.gu.fms.server.planning.api;

import org.gu.fms.server.platform.crud.VersionedRequest;

import java.math.BigDecimal;

/**
 * Assumptions of the three scenarios, in percent (100 = as observed), 0 to 300, at most 2 decimals. Collections:
 * share of the expected collections; costs: share of the usual operating costs.
 */
public record PlanningAssumptionsForm(Long version, BigDecimal prudentCollections, BigDecimal prudentCosts,
                                      BigDecimal baseCollections, BigDecimal baseCosts,
                                      BigDecimal optimisticCollections, BigDecimal optimisticCosts)
        implements VersionedRequest {
}
