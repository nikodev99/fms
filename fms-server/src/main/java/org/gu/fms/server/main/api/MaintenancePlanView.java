package org.gu.fms.server.main.api;

import org.gu.fms.domain.maintenance.DueStatus;
import org.gu.fms.domain.vehicle.VehicleStatus;

import java.time.LocalDate;

/**
 * A plan with its computed due date. {@code lastDoneDate}/{@code lastDoneKm}: the reference typed in the plan;
 * {@code doneDate}/{@code doneKm}: the last service actually retained (latest of the reference and the recorded
 * interventions of that type, else the vehicle's service date), from which {@code nextDueDate}/{@code nextDueKm} and
 * {@code status} are computed with the alert delays of Settings › Fleet.
 */
public record MaintenancePlanView(long id, long version, long vehicleId, String registration,
                                  VehicleStatus vehicleStatus, Long currentMileage, long typeId, String typeName,
                                  Long intervalDays, Long intervalKm, LocalDate lastDoneDate, Long lastDoneKm,
                                  boolean active, String notes, LocalDate doneDate, Long doneKm,
                                  LocalDate nextDueDate, Long nextDueKm, DueStatus status) {
}
