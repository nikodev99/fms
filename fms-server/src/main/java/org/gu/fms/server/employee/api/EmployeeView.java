package org.gu.fms.server.employee.api;

import org.gu.fms.domain.driver.MaritalStatus;
import org.gu.fms.domain.employee.EmployeeStatus;

import java.time.Instant;
import java.time.LocalDate;

/**
 * An employee. {@code userName} / {@code userRole}: the linked member, null without access; {@code self}: the record of
 * the member reading it.
 */
public record EmployeeView(Long id, long version, String lastName, String firstName, String displayName,
                           String jobTitle, String phone, Long userId, String userName, String userRole, boolean self,
                           LocalDate hireDate, LocalDate endDate, EmployeeStatus status, long monthlySalary,
                           boolean cnssSubject, String cnssNumber, boolean itsSubject, MaritalStatus maritalStatus,
                           Integer dependentChildren, String notes, String currency, Instant createdAt,
                           Instant updatedAt) {
}
