/** Mirrors of the server's collection views (collection/api). Amounts are minor units of `currency`. */
export type CollectionKind = "COLLECTION" | "CREDIT_NOTE";
export type DaySituation = "NORMAL" | "EXEMPT";
export const CALENDAR_STATES = ["FULL", "PARTIAL", "MISSED", "EXEMPT", "REST", "BONUS", "PENDING", "NONE"] as const;
export type CalendarState = (typeof CALENDAR_STATES)[number];
export const LEDGER_RUBRICS = ["SHORTAGE", "ADVANCE", "OTHER_DEBT"] as const;
export type LedgerRubric = (typeof LEDGER_RUBRICS)[number];
export const LEDGER_SOURCES = [
    "DAILY_POINT", "REGULARISATION", "ADVANCE", "ADVANCE_REPAYMENT", "PAYROLL", "MANUAL", "OPENING", "DEPOSIT",
] as const;
export type LedgerSource = (typeof LEDGER_SOURCES)[number];

export interface Collection {
    id: number;
    version: number;
    date: string;
    recordedAt: string;
    driverId: number;
    driverName: string;
    vehicleId: number;
    registration: string;
    accountId: number;
    accountName: string;
    amount: number;
    kind: CollectionKind;
    status: "VALID" | "CREDITED";
    /** Credit note: the collection it cancels. */
    originId: number | null;
    /** Credited collection: its credit note. */
    creditNoteId: number | null;
    cashier: string;
    reason: string | null;
    notes: string | null;
    /** Message key: why it cannot be changed directly; null = today's change is still possible. */
    lockReason: string | null;
    currency: string;
}

export interface Collections {
    rows: Collection[];
    /** Collections - credit notes of the period. */
    received: number;
    entries: number;
    currency: string;
}

export interface CollectionRequest {
    version?: number;
    date: string | null;
    driverId: number | null;
    vehicleId: number | null;
    accountId: number | null;
    amount: number | null;
    reason: string | null;
    notes: string | null;
}

export interface PointRow {
    date: string;
    driverId: number;
    driverName: string;
    vehicleId: number | null;
    registration: string | null;
    plannedExpected: number;
    received: number;
    vehicleUnavailable: boolean;
    validated: boolean;
    expected: number;
    difference: number;
    situation: DaySituation;
    reason: string | null;
    validatedBy: string | null;
    validatedAt: string | null;
}

export interface DailyPointDay {
    date: string;
    covered: boolean;
    restDay: boolean;
    rows: PointRow[];
    pending: number;
    expected: number;
    received: number;
    difference: number;
    canValidate: boolean;
    currency: string;
}

export interface PointDecision {
    driverId: number;
    situation: DaySituation;
    reason: string | null;
}

export interface CalendarCell {
    date: string;
    expected: number;
    received: number;
    state: CalendarState;
}

export interface CalendarRow {
    driverId: number;
    label: string;
    cells: CalendarCell[];
    expected: number;
    received: number;
    missing: number;
    workedDays: number;
    exemptDays: number;
    entries: number;
    rateBp: number | null;
    belowObjective: boolean;
}

export interface Calendar {
    from: string;
    to: string;
    rows: CalendarRow[];
    summary: {
        expected: number;
        workedDays: number;
        received: number;
        entries: number;
        missing: number;
        exemptDays: number;
        rateBp: number | null;
        driversBelowObjective: number;
    };
    objectiveBp: number;
    redThresholdBp: number;
    currency: string;
}

export interface DriverAccount {
    driverId: number;
    driverName: string;
    status: "ACTIVE" | "SUSPENDED" | "LEFT";
    shortage: number;
    advance: number;
    otherDebt: number;
    totalDue: number;
    credit: number;
    currency: string;
}

export interface DriverAccounts {
    rows: DriverAccount[];
    totalDue: number;
    debtors: number;
    currency: string;
}

export interface LedgerMovement {
    id: number;
    date: string;
    recordedAt: string;
    rubric: LedgerRubric;
    amount: number;
    source: LedgerSource;
    sourceId: number | null;
    label: string;
    userName: string;
}

export interface AdjustmentRequest {
    date: string | null;
    rubric: LedgerRubric;
    amount: number | null;
    label: string | null;
}

export const STATE_COLORS: Record<CalendarState, string> = {
    FULL: "#389e0d",
    PARTIAL: "#d48806",
    MISSED: "#cf1322",
    EXEMPT: "#5b7aa8",
    REST: "#8c8c8c",
    BONUS: "#52c41a",
    PENDING: "#1d5bb8",
    NONE: "transparent",
};
