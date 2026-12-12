/** Mirrors of the server's EmployeeView / EmployeeRequest / EmployeeMember (employee/api). Amounts: minor units. */
import type { MaritalStatus } from "../drivers/types";
import type { Role } from "../team/types";

export const EMPLOYEE_STATUSES = ["ACTIVE", "INACTIVE"] as const;
export type EmployeeStatus = (typeof EMPLOYEE_STATUSES)[number];

export interface Employee {
    id: number;
    version: number;
    lastName: string;
    firstName: string | null;
    displayName: string;
    jobTitle: string;
    phone: string | null;
    /** Linked member (access to FMS), null without access. */
    userId: number | null;
    userName: string | null;
    userRole: Role | null;
    /** The record of the member reading it. */
    self: boolean;
    hireDate: string;
    endDate: string | null;
    status: EmployeeStatus;
    monthlySalary: number;
    cnssSubject: boolean;
    cnssNumber: string | null;
    itsSubject: boolean;
    maritalStatus: MaritalStatus | null;
    dependentChildren: number | null;
    notes: string | null;
    currency: string;
    createdAt: string;
    updatedAt: string;
}

export interface EmployeeRequest {
    version: number | undefined;
    lastName: string;
    firstName: string | null;
    jobTitle: string;
    phone: string | null;
    userId: number | null;
    hireDate: string | null;
    endDate: string | null;
    status: EmployeeStatus;
    monthlySalary: number | null;
    cnssSubject: boolean;
    cnssNumber: string | null;
    itsSubject: boolean;
    maritalStatus: MaritalStatus | null;
    dependentChildren: number | null;
    notes: string | null;
}

/** A member a record can be linked to; employeeId: the record already linked to him. */
export interface EmployeeMember {
    userId: number;
    fullName: string;
    role: Role;
    self: boolean;
    employeeId: number | null;
}
