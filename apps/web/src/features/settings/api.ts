import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { invalidateFleet } from "@/lib/fleetQueries";
import { api, put } from "@/lib/api";

/** Mirrors server SettingsSection: who may change what (fixed rights of the four roles). */
export type SettingsSection =
    | "OPERATIONS"
    | "COMPANY"
    | "REGIONAL"
    | "FLEET"
    | "COLLECTION_POLICY"
    | "TRANSACTION_CATEGORIES"
    | "PAYROLL"
    | "PROVISIONS"
    | "SECURITY"
    | "FUNDS"
    | "PLANNING";

/** Feature keys of gu-subscription gated by Settings (server FmsFeatures). */
export type SettingsFeature = "repair_threshold" | "advanced_provisions" | "fund_accounting" | "advanced_loans"
    | "vehicle_profitability" | "driver_comparison" | "period_comparison" | "cash_forecast"
    | "advanced_forecasting" | "vehicle_economics" | "fleet_simulation" | "financing_analysis" | "vehicle_provisions";

/**
 * Server ModuleArea: FLEET (owner, fleet manager), CASH (owner, cashier), TREASURY (+ accountant), TREASURY_CONTROL
 * (owner), PAYROLL (owner, accountant — also the only readers of the payslips), PAYROLL_CONTROL (owner), LOANS (owner,
 * accountant).
 */
export type ModuleArea = "FLEET" | "CASH" | "TREASURY" | "TREASURY_CONTROL" | "PAYROLL" | "PAYROLL_CONTROL" | "LOANS";

/** GET /api/settings/access (server SettingsAccess.AccessView). */
export interface SettingsAccessView {
    role: string;
    canWrite: boolean;
    sections: Record<SettingsSection, { editable: boolean; reason: "ROLE" | "SUBSCRIPTION" | null }>;
    /** What the member may change outside Settings (server ModuleArea): FLEET = vehicles, drivers, maintenance, documents. */
    modules: Record<ModuleArea, { editable: boolean; reason: "ROLE" | "SUBSCRIPTION" | null }>;
    features: Record<SettingsFeature, { entitled: boolean; availableIn: string[] }>;
}

// ---------------------------------------------------------------- forms (GET / PUT /api/settings/{name})

export type ClosingFrequency = "DAY" | "WEEK" | "MONTH";
export const CLOSING_FREQUENCIES: ClosingFrequency[] = ["DAY", "WEEK", "MONTH"];

export interface OperationsForm {
    version: number;
    startDate: string | null;
    frequency: ClosingFrequency;
    startLocked: boolean;
    firstRecordDate: string | null;
    today: string;
}

export interface CompanyForm {
    version: number;
    name: string | null;
    legalForm: string | null;
    rccm: string | null;
    niu: string | null;
    address: string | null;
    city: string | null;
    phone: string | null;
    email: string | null;
    hasLogo: boolean;
}

export interface RegionalForm {
    version: number;
    country: string;
    currency: string;
    timeZone: string;
    currencyDigits: number;
    currencyLocked: boolean;
    countries: string[];
    currencies: { code: string; fractionDigits: number }[];
}

export interface FleetPreferencesForm {
    version: number;
    /** Minor units; null = no default threshold. */
    defaultRepairThreshold: number | null;
    repairWarningPercent: number | null;
    documentAlertDays: number | null;
    maintenanceAlertDays: number | null;
    maintenanceAlertKm: number | null;
    loanAlertDays: number | null;
}

export const DAYS = ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY"] as const;
export type Day = (typeof DAYS)[number];

export interface CollectionPolicyForm {
    version: number;
    restDays: Day[];
    objective: number | null;
    redThreshold: number | null;
}

export interface ItsSettingsForm {
    version: number;
    enabled: boolean;
    abatement: number | null;
    /** Minor units. */
    minimumTax: number | null;
    legalSource: string | null;
}

export interface RecoveryPolicyForm {
    version: number;
    recoverAdvances: boolean;
    recoverShortages: boolean;
    recoverOtherDebts: boolean;
    debtCap: number | null;
}

/**
 * Whether the collections fund the loans through the Emprunts GL (server FundPolicyForm, ADR SaaS-013): on by
 * default; off, the GL is switched off (no due, no share, no alert) and the instalments are paid by the owner's.
 */
/** How the collections are shared out among the envelopes (ADR SaaS-014). */
export type DistributionMode = "DAY_DUES" | "DAY_DUES_THEN_LATE" | "PRIORITY";

export interface FundPolicyForm {
    version: number;
    loansFunded: boolean;
    distribution: DistributionMode;
}

/** Scenario assumptions in percent (100 = as observed), 0 to 300 (ADR SaaS-013). */
export interface PlanningAssumptionsForm {
    version: number;
    prudentCollections: number;
    prudentCosts: number;
    baseCollections: number;
    baseCosts: number;
    optimisticCollections: number;
    optimisticCosts: number;
}

/** Inactivity sign-out, set by the owner for every member (server SecurityPolicyForm). */
export interface SecurityPolicyForm {
    version: number;
    idleTimeoutMinutes: number;
    minMinutes: number;
    maxMinutes: number;
}

export type FormName =
    | "operations"
    | "company"
    | "regional"
    | "fleet"
    | "collection-policy"
    | "its"
    | "recoveries"
    | "security"
    | "funds"
    | "planning";

export const settingsKeys = {
    access: ["settings", "access"] as const,
    form: (name: FormName) => ["settings", "form", name] as const,
    list: (endpoint: string) => ["settings", "list", endpoint] as const,
};

export function useSettingsAccess() {
    return useQuery({
        queryKey: settingsKeys.access,
        queryFn: () => api<SettingsAccessView>("/api/settings/access"),
        staleTime: 60_000,
    });
}

export function useSettingsForm<F>(name: FormName) {
    return useQuery({ queryKey: settingsKeys.form(name), queryFn: () => api<F>(`/api/settings/${name}`) });
}

export function useSaveSettingsForm<F>(name: FormName) {
    const client = useQueryClient();
    return useMutation({
        mutationFn: (body: unknown) => put<F>(`/api/settings/${name}`, body),
        onSuccess: async (saved) => {
            client.setQueryData(settingsKeys.form(name), saved);
            // start date, alert delays, repair threshold: the alerts and statuses depend on them
            await invalidateFleet(client);
        },
    });
}

// ---------------------------------------------------------------- reference lists

export interface VehicleCategoryItem {
    id: number;
    version: number;
    name: string;
    sortOrder: number;
    active: boolean;
}

export type DocumentSubject = "VEHICLE" | "DRIVER";
export interface DocumentTypeItem {
    id: number;
    version: number;
    name: string;
    subject: DocumentSubject;
    mandatory: boolean;
    active: boolean;
}

export type MaintenanceKind = "SERVICE" | "REPAIR";
export interface MaintenanceTypeItem {
    id: number;
    version: number;
    name: string;
    kind: MaintenanceKind;
    defaultIntervalDays: number | null;
    defaultIntervalKm: number | null;
    active: boolean;
}

export type TransactionDirection = "INFLOW" | "OUTFLOW";
export const TRANSACTION_NATURES = [
    "OPERATING",
    "FINANCIAL_CHARGE",
    "PAYROLL",
    "DRIVER_ACCOUNT",
    "FINANCING",
    "INVESTMENT",
    "TRANSFER",
] as const;
export type TransactionNature = (typeof TRANSACTION_NATURES)[number];
export interface TransactionCategoryItem {
    id: number;
    version: number;
    code: string | null;
    name: string;
    direction: TransactionDirection;
    nature: TransactionNature;
    directEntry: boolean;
    requiresVehicle: boolean;
    system: boolean;
    active: boolean;
    used: boolean;
}

export type ContributionGroup = "CNSS" | "CAMU" | "PAYROLL_TAX" | "OTHER";
export type ContributionPayer = "EMPLOYEE" | "EMPLOYER";
export interface PayrollContributionItem {
    id: number;
    version: number;
    code: string;
    name: string;
    group: ContributionGroup;
    payer: ContributionPayer;
    rate: number;
    monthlyCeiling: number | null;
    monthlyFloor: number | null;
    enabled: boolean;
    effectiveFrom: string;
    legalSource: string;
    verified: boolean;
}

export interface ItsBandItem {
    id: number;
    version: number;
    effectiveFrom: string;
    upTo: number | null;
    rate: number | null;
    fixedAmount: number | null;
}

export const ALLOCATION_PURPOSES = [
    "MAINTENANCE",
    "MAJOR_REPAIRS",
    "INSURANCE_DOCUMENTS",
    "DRIVER_PAY",
    "PAYROLL_CHARGES",
    "TAXES",
    "LOAN_REPAYMENT",
    "RESERVE",
    "OWNER_INCOME",
    "OTHER",
] as const;
export type AllocationPurpose = (typeof ALLOCATION_PURPOSES)[number];
export const ALLOCATION_BASES = [
    "COLLECTIONS_PERCENT",
    "NET_COLLECTIONS_PERCENT",
    "FIXED_MONTHLY",
    "FIXED_MONTHLY_PER_VEHICLE",
    "PER_KM",
] as const;
export type AllocationBasis = (typeof ALLOCATION_BASES)[number];
/** Same split as the server AllocationPlanRules: these need the advanced_provisions feature. */
export const ADVANCED_BASES: readonly AllocationBasis[] = ["NET_COLLECTIONS_PERCENT", "FIXED_MONTHLY_PER_VEHICLE", "PER_KM"];
export const isPercentBasis = (b: AllocationBasis | null | undefined) =>
    b === "COLLECTIONS_PERCENT" || b === "NET_COLLECTIONS_PERCENT";
export interface AllocationRuleItem {
    id: number;
    version: number;
    name: string;
    purpose: AllocationPurpose;
    basis: AllocationBasis;
    rate: number | null;
    amount: number | null;
    active: boolean;
    method: string;
    advanced: boolean;
    /** A provision for that vehicle only (Premium vehicle_provisions); null: the whole fleet. */
    vehicleId: number | null;
}

export function useIncompleteItsScales() {
    return useQuery({
        queryKey: ["settings", "list", "/api/its-bands", "incomplete"],
        queryFn: () => api<string[]>("/api/its-bands/incomplete"),
    });
}
