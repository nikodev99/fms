package org.gu.fms.server.employee.api;

import org.gu.fms.domain.driver.MaritalStatus;
import org.gu.fms.domain.employee.EmployeeStatus;

import java.time.LocalDate;

/**
 * An employee to create or update. {@code userId}: member of the organisation linked to the record (null without
 * access); {@code monthlySalary} in minor units.
 */
public record EmployeeRequest(Long version, String lastName, String firstName, String jobTitle, String phone,
                              Long userId, LocalDate hireDate, LocalDate endDate, EmployeeStatus status,
                              Long monthlySalary, Boolean cnssSubject, String cnssNumber, Boolean itsSubject,
                              MaritalStatus maritalStatus, Integer dependentChildren, String notes) {
}
