/** Mirrors of the server's ReportViews (report/api, ADR SaaS-009). Amounts: minor units; ratios: basis points. */
import type { Direction } from "../treasury/types";

export const REPORT_TABS = ["vehicles", "drivers", "comparison", "forecast"] as const;
export type ReportTab = (typeof REPORT_TABS)[number];

export interface VehicleRow {
    vehicleId: number;
    registration: string;
    revenue: number;
    operatingCosts: number;
    repairs: number;
    salaries: number;
    financialCharges: number;
    /** revenue − costs − repairs − salaries − financial charges */
    profit: number;
    principalRepaid: number;
    /** profit − principal repaid: what the vehicle really left in the cash */
    cash: number;
    marginBp: number | null;
    lifetimeProfit: number;
    purchasePrice: number | null;
    /** lifetime profit ÷ purchase price */
    paybackBp: number | null;
}

export interface VehiclesReport {
    from: string;
    to: string;
    vehicles: VehicleRow[];
    revenue: number;
    profit: number;
    currency: string;
}

export interface DriverRow {
    driverId: number;
    name: string;
    expected: number;
    received: number;
    missing: number;
    rateBp: number | null;
    fullDays: number;
    partialDays: number;
    missedDays: number;
    exemptDays: number;
    /** full days ÷ (full + partial + missed) */
    regularityBp: number | null;
    projectedExpected: number;
    projectedReceived: number;
    rank: number;
}

export interface DriversReport {
    from: string;
    to: string;
    today: string;
    projected: boolean;
    drivers: DriverRow[];
    expected: number;
    received: number;
    projectedExpected: number;
    projectedReceived: number;
    currency: string;
}

export interface MonthFigures {
    month: string;
    revenue: number;
    charges: number;
    result: number;
    collections: number;
    cashIn: number;
    cashOut: number;
}

export interface Changes {
    revenue: number | null;
    charges: number | null;
    result: number | null;
    collections: number | null;
}

export interface CategoryCompare {
    categoryId: number;
    name: string;
    direction: Direction;
    current: number;
    previous: number;
    changeBp: number | null;
}

export interface ComparisonReport {
    month: string;
    previousMonth: string;
    current: MonthFigures;
    previous: MonthFigures;
    changes: Changes;
    yearToDate: MonthFigures;
    previousYearToDate: MonthFigures;
    yearToDateChanges: Changes;
    /** Every month from January of last year to `month`. */
    series: MonthFigures[];
    categories: CategoryCompare[];
    currency: string;
}

export type ForecastVerdict = "ENOUGH" | "TIGHT" | "SHORT";

export interface ForecastPeriod {
    month: string;
    opening: number;
    collections: number;
    outflows: number;
    closing: number;
    lines: { key: string; amount: number }[];
}

export interface ForecastReport {
    today: string;
    recoveryBp: number;
    usualExpenses: number;
    forecast: { today: number; current: ForecastPeriod; next: ForecastPeriod; verdict: ForecastVerdict };
    /** Money already set aside in the funds (GL on), null otherwise. */
    reserved: number | null;
    currency: string;
}

export interface LoanStatement {
    loanId: number;
    label: string;
    principal: number;
    paidPrincipal: number;
    paidInterest: number;
    paidInsurance: number;
    outstanding: number;
    remainingInterest: number;
    remainingInsurance: number;
    dueCount: number;
    lastDueDate: string | null;
    nextDueDate: string | null;
    nextDueAmount: number | null;
    fundBalance: number | null;
    /** Share of the next instalment the loan's fund already holds. */
    coverBp: number | null;
    currency: string;
}
