package org.gu.fms.server.main.api;

import org.gu.fms.server.platform.crud.VersionedRequest;

import java.time.LocalDate;

/**
 * Body of POST /api/maintenance/events and PUT /api/maintenance/events/{id}. The nature (service / repair) comes from
 * the type; the vehicle of a recorded intervention cannot change.
 *
 * @param cost    minor units of the organisation currency (charge of the vehicle; its payment comes with Treasury)
 * @param mileage odometer read; raises the vehicle's mileage when higher
 */
public record MaintenanceEventRequest(Long version, Long vehicleId, Long typeId, LocalDate date, Long mileage,
                                      String description, String supplier, Long cost, String notes)
        implements VersionedRequest {
}
