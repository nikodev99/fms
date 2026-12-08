package org.gu.fms.server.driver.api;

import org.gu.fms.domain.driver.DriverAssignment;

import java.time.LocalDate;

/**
 * JSON shape of an assignment, with the names to display. {@code state}: CURRENT, UPCOMING or ENDED on the
 * organisation's today.
 */
public record AssignmentView(long id, long version, long driverId, String driverName, long vehicleId,
                             String registration, DriverAssignment.AssignmentRole role, LocalDate startDate, LocalDate endDate,
                             Long expectedDaily, String notes, String currency, State state) {

    public enum State { CURRENT, UPCOMING, ENDED }
}
