package org.gu.fms.server.driver.api;

import org.gu.fms.domain.driver.DriverAssignment;
import org.gu.fms.server.platform.crud.VersionedRequest;

import java.time.LocalDate;

/**
 * Body of POST /api/assignments and PUT /api/assignments/{id}. On a PUT, driver, vehicle and role must be the stored
 * ones (they are fixed: end the assignment and create another one to change them).
 *
 * @param endDate       last day included; null = in progress
 * @param expectedDaily expected daily collection of this driver on this vehicle, minor units; null or 0 = none
 */
public record AssignmentRequest(Long version, Long driverId, Long vehicleId, DriverAssignment.AssignmentRole role, LocalDate startDate,
                                LocalDate endDate, Long expectedDaily, String notes) implements VersionedRequest {
}
