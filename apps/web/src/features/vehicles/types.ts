/** Mirrors fms-domain enums and the server's VehicleView / VehicleRequest records. */
export const VEHICLE_STATUSES = [
    "ACTIVE",
    "UNDER_MAINTENANCE",
    "TEMPORARILY_UNAVAILABLE",
    "IMMOBILISED",
    "SOLD",
    "INACTIVE",
] as const;
export type VehicleStatus = (typeof VEHICLE_STATUSES)[number];

export const ACQUISITION_METHODS = ["CASH", "LOAN", "OTHER"] as const;
export type AcquisitionMethod = (typeof ACQUISITION_METHODS)[number];

export interface Vehicle {
    id: number;
    version: number;
    registration: string;
    make: string;
    model: string;
    categoryId: number;
    categoryName: string | null;
    status: VehicleStatus;
    acquisitionDate: string | null;
    serviceDate: string;
    acquisitionMethod: AcquisitionMethod | null;
    /** Minor units of `currency`. */
    purchasePrice: number | null;
    currentMileage: number | null;
    /** Minor units of `currency`. */
    repairThreshold: number | null;
    notes: string | null;
    currency: string;
    createdAt: string;
    updatedAt: string;
}

export interface VehicleRequest {
    version?: number;
    registration: string | null;
    make: string | null;
    model: string | null;
    categoryId: number | null;
    status: VehicleStatus | null;
    acquisitionDate: string | null;
    serviceDate: string | null;
    acquisitionMethod: AcquisitionMethod | null;
    purchasePrice: number | null;
    currentMileage: number | null;
    repairThreshold: number | null;
    notes: string | null;
}

export interface VehicleCategory {
    id: number;
    version: number;
    name: string;
    sortOrder: number;
    active: boolean;
}

/** Tag colours per status (antd preset names). */
export const STATUS_COLORS: Record<VehicleStatus, string> = {
    ACTIVE: "green",
    UNDER_MAINTENANCE: "gold",
    TEMPORARILY_UNAVAILABLE: "default",
    IMMOBILISED: "red",
    SOLD: "purple",
    INACTIVE: "default",
};
