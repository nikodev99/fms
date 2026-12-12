package org.gu.fms.server.employee.api;

/** A member of the organisation for the link of an employee record; {@code employeeId}: the record linked to him. */
public record EmployeeMember(long userId, String fullName, String role, boolean self, Long employeeId) {
}
