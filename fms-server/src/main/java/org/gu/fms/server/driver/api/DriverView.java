package org.gu.fms.server.driver.api;

import org.gu.fms.domain.driver.Driver;
import org.gu.fms.domain.driver.DriverAssignment;
import org.gu.fms.domain.driver.MaritalStatus;
import org.gu.fms.domain.driver.PayScheme;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * JSON shape of a driver. Amounts in minor units of {@code currency}; {@code commissionRate} in percent.
 * {@code vehicles}: what the driver drives today (assignments in progress). Also the audit snapshot (without
 * {@code vehicles}, which belong to the assignments' own trace).
 */
public record DriverView(long id, long version, String lastName, String firstName, String displayName, String phone,
                         String address, String idNumber, LocalDate hireDate, Driver.DriverStatus status, PayScheme payScheme,
                         Long fixedSalary, BigDecimal commissionRate, Long dailyTarget, Long depositAgreed,
                         boolean cnssSubject, String cnssNumber, boolean itsSubject, MaritalStatus maritalStatus,
                         Integer dependentChildren, String notes, String currency, List<DrivenVehicle> vehicles,
                         Instant createdAt, Instant updatedAt) {

    /** A vehicle the driver drives today, and in which role. */
    public record DrivenVehicle(long vehicleId, String registration, DriverAssignment.AssignmentRole role) {
    }
}
