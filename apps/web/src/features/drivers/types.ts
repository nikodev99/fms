/** Mirrors fms-domain enums and the server's DriverView / AssignmentView records. */
export const DRIVER_STATUSES = ["ACTIVE", "SUSPENDED", "LEFT"] as const;
export type DriverStatus = (typeof DRIVER_STATUSES)[number];

export const PAY_SCHEMES = ["FIXED", "PERCENTAGE", "FIXED_PLUS_COMMISSION"] as const;
export type PayScheme = (typeof PAY_SCHEMES)[number];

export const MARITAL_STATUSES = ["SINGLE", "MARRIED", "DIVORCED", "WIDOWED"] as const;
export type MaritalStatus = (typeof MARITAL_STATUSES)[number];

export const ASSIGNMENT_ROLES = ["PRIMARY", "REPLACEMENT", "NIGHT"] as const;
export type AssignmentRole = (typeof ASSIGNMENT_ROLES)[number];

export interface DrivenVehicle {
    vehicleId: number;
    registration: string;
    role: AssignmentRole;
}

export interface Driver {
    id: number;
    version: number;
    lastName: string;
    firstName: string;
    displayName: string;
    phone: string;
    address: string | null;
    idNumber: string | null;
    hireDate: string | null;
    status: DriverStatus;
    payScheme: PayScheme;
    /** Minor units of `currency` (also dailyTarget, depositAgreed). */
    fixedSalary: number | null;
    /** Percent (30.5 = 30,5 %). */
    commissionRate: number | null;
    dailyTarget: number | null;
    depositAgreed: number | null;
    cnssSubject: boolean;
    cnssNumber: string | null;
    itsSubject: boolean;
    maritalStatus: MaritalStatus | null;
    dependentChildren: number | null;
    notes: string | null;
    currency: string;
    /** Vehicles driven today. */
    vehicles: DrivenVehicle[];
    createdAt: string;
    updatedAt: string;
}

export type DriverRequest = Omit<Driver, "id" | "displayName" | "currency" | "vehicles" | "createdAt" | "updatedAt" | "version"> & {
    version?: number;
};

export interface Assignment {
    id: number;
    version: number;
    driverId: number;
    driverName: string;
    vehicleId: number;
    registration: string;
    role: AssignmentRole;
    startDate: string;
    endDate: string | null;
    expectedDaily: number | null;
    notes: string | null;
    currency: string;
    state: "CURRENT" | "UPCOMING" | "ENDED";
}

export interface AssignmentRequest {
    version?: number;
    driverId: number | null;
    vehicleId: number | null;
    role: AssignmentRole | null;
    startDate: string | null;
    endDate: string | null;
    expectedDaily: number | null;
    notes: string | null;
}

export const DRIVER_STATUS_COLORS: Record<DriverStatus, string> = {
    ACTIVE: "green",
    SUSPENDED: "red",
    LEFT: "default",
};

export const ASSIGNMENT_STATE_COLORS: Record<Assignment["state"], string> = {
    CURRENT: "green",
    UPCOMING: "blue",
    ENDED: "default",
};
