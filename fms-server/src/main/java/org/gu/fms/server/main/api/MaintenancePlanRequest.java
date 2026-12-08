package org.gu.fms.server.main.api;

import org.gu.fms.server.platform.crud.VersionedRequest;

import java.time.LocalDate;

/**
 * Body of POST /api/maintenance/plans and PUT /api/maintenance/plans/{id}. Interval in days, km or both (the first
 * reached wins). {@code lastDoneDate}/{@code lastDoneKm}: optional reference for a service done before FMS.
 */
public record MaintenancePlanRequest(Long version, Long vehicleId, Long typeId, Long intervalDays, Long intervalKm,
                                     LocalDate lastDoneDate, Long lastDoneKm, Boolean active, String notes)
        implements VersionedRequest {
}
