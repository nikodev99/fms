package org.gu.fms.server.settings.api;

import org.gu.fms.server.platform.crud.VersionedRequest;

import java.math.BigDecimal;

/**
 * GET/PUT /api/settings/recoveries.
 *
 * @param debtCap cap of shortages + other debts recovered, percent of the net before recoveries
 */
public record RecoveryPolicyForm(Long version, Boolean recoverAdvances, Boolean recoverShortages,
                                 Boolean recoverOtherDebts, BigDecimal debtCap) implements VersionedRequest {
}
