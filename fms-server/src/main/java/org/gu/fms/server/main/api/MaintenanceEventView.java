package org.gu.fms.server.main.api;

import org.gu.fms.domain.maintenance.MaintenanceEvent.*;

import java.time.Instant;
import java.time.LocalDate;

/**
 * JSON shape of an intervention (also the audit snapshot). {@code cost} in minor units of {@code currency}.
 *
 * @param paid      payments recorded (neither reversed nor reversals)
 * @param remaining still to pay (0 for a cancelled intervention)
 */
public record MaintenanceEventView(long id, long version, long vehicleId, String registration, long typeId,
                                   String typeName, MaintenanceKind kind, LocalDate date, Long mileage,
                                   String description, String supplier, long cost, MaintenanceEventStatus status,
                                   String cancelReason, String notes, String currency, Instant recordedAt,
                                   long paid, long remaining) {
}
