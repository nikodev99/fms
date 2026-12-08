package org.gu.fms.server.main.api;

import org.gu.fms.domain.maintenance.MaintenanceEvent;

import java.time.Instant;
import java.time.LocalDate;

/** JSON shape of an intervention (also the audit snapshot). {@code cost} in minor units of {@code currency}. */
public record MaintenanceEventView(long id, long version, long vehicleId, String registration, long typeId,
                                   String typeName, MaintenanceEvent.MaintenanceKind kind, LocalDate date, Long mileage,
                                   String description, String supplier, long cost, MaintenanceEvent.MaintenanceEventStatus status,
                                   String cancelReason, String notes, String currency, Instant recordedAt) {
}
