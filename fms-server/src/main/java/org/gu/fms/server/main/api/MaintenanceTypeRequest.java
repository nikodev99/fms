package org.gu.fms.server.main.api;

import org.gu.fms.domain.maintenance.MaintenanceEvent.MaintenanceKind;
import org.gu.fms.server.platform.crud.VersionedRequest;

/**
 * Body of POST /api/maintenance-types and PUT /api/maintenance-types/{id}.
 *
 * @param defaultIntervalDays interval proposed when a maintenance plan is created (optional)
 * @param defaultIntervalKm   mileage interval proposed (optional)
 */
public record MaintenanceTypeRequest(Long version, String name, MaintenanceKind kind, Long defaultIntervalDays,
                                     Long defaultIntervalKm, Boolean active) implements VersionedRequest {
}
