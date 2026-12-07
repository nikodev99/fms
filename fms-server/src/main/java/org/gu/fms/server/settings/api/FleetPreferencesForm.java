package org.gu.fms.server.settings.api;

import org.gu.fms.server.platform.crud.VersionedRequest;

import java.math.BigDecimal;

/**
 * GET/PUT /api/settings/fleet.
 *
 * @param defaultRepairThreshold minor units, proposed on a new vehicle; null = none ({@code repair_threshold} feature)
 * @param repairWarningPercent   share of the threshold from which a vehicle is "close" ({@code repair_threshold})
 */
public record FleetPreferencesForm(Long version, Long defaultRepairThreshold, BigDecimal repairWarningPercent,
                                   Long documentAlertDays, Long maintenanceAlertDays, Long maintenanceAlertKm,
                                   Long loanAlertDays) implements VersionedRequest {
}
