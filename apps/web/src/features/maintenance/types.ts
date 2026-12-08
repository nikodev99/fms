import type { VehicleStatus } from "../vehicles/types";

/** Mirrors the server's maintenance records (MaintenancePlanView, MaintenanceEventView, RepairView). */
export const DUE_STATUSES = ["OVERDUE", "DUE_SOON", "OK", "NOT_STARTED", "INACTIVE"] as const;
export type DueStatus = (typeof DUE_STATUSES)[number];
export type MaintenanceKind = "SERVICE" | "REPAIR";
export type RepairLevel = "NO_THRESHOLD" | "OK" | "APPROACHING" | "REACHED";

export interface MaintenancePlan {
    id: number;
    version: number;
    vehicleId: number;
    registration: string;
    vehicleStatus: VehicleStatus;
    currentMileage: number | null;
    typeId: number;
    typeName: string;
    intervalDays: number | null;
    intervalKm: number | null;
    /** Reference typed in the plan. */
    lastDoneDate: string | null;
    lastDoneKm: number | null;
    active: boolean;
    notes: string | null;
    /** Last service retained (reference, interventions, or the vehicle's service date). */
    doneDate: string | null;
    doneKm: number | null;
    nextDueDate: string | null;
    nextDueKm: number | null;
    status: DueStatus;
}

export interface MaintenancePlanRequest {
    version?: number;
    vehicleId: number | null;
    typeId: number | null;
    intervalDays: number | null;
    intervalKm: number | null;
    lastDoneDate: string | null;
    lastDoneKm: number | null;
    active: boolean;
    notes: string | null;
}

export interface MaintenanceEvent {
    id: number;
    version: number;
    vehicleId: number;
    registration: string;
    typeId: number;
    typeName: string;
    kind: MaintenanceKind;
    date: string;
    mileage: number | null;
    description: string | null;
    supplier: string | null;
    /** Minor units of `currency`. */
    cost: number;
    status: "RECORDED" | "CANCELLED";
    cancelReason: string | null;
    notes: string | null;
    currency: string;
    recordedAt: string;
    /** Payments recorded (neither reversed nor reversals). */
    paid: number;
    /** Still to pay (0 for a cancelled intervention). */
    remaining: number;
}

export interface MaintenanceEventRequest {
    version?: number;
    vehicleId: number | null;
    typeId: number | null;
    date: string | null;
    mileage: number | null;
    description: string | null;
    supplier: string | null;
    cost: number | null;
    notes: string | null;
}

export interface RepairRow {
    vehicleId: number;
    registration: string;
    vehicleStatus: VehicleStatus;
    purchasePrice: number | null;
    repairs: number;
    total: number;
    /** Null when the plan does not include repair thresholds (thresholdEntitled = false). */
    threshold: number | null;
    usedPercent: number | null;
    level: RepairLevel | null;
    thresholdEntitled: boolean;
    currency: string;
}

export const DUE_COLORS: Record<DueStatus, string> = {
    OVERDUE: "red",
    DUE_SOON: "gold",
    OK: "green",
    NOT_STARTED: "default",
    INACTIVE: "default",
};

export const LEVEL_COLORS: Record<RepairLevel, string> = {
    NO_THRESHOLD: "default",
    OK: "green",
    APPROACHING: "gold",
    REACHED: "red",
};
