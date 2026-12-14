/** Mirrors of the server's FundViews (fund/api): funds (GL) of ADR SaaS-009. Amounts: minor units of `currency`. */
import type { AllocationBasis, AllocationPurpose } from "../settings/api";

export type FundKind = "PROVISION" | "PAYROLL" | "LOAN" | "TAX";
export type FundEntryKind = "ALLOCATION" | "SPENDING" | "REVERSAL" | "TRANSFER" | "WITHHOLDING" | "RELEASE";
export const TAX_PERIODICITIES = ["MONTHLY", "QUARTERLY", "YEARLY"] as const;
export type TaxPeriodicity = (typeof TAX_PERIODICITIES)[number];

/**
 * An envelope with its balance today and the month's movements: owed (dues created), allocated (received from the
 * collections), spent (outflows paid, reversals deducted), transferred (owner), regularised (payslips); backlog: owed
 * and not received yet.
 */
export interface Fund {
    id: number;
    kind: FundKind;
    /** GL number, 5 digits inspired by SYSCOHADA (42200 Salaires, 44000 Taxes, 16200 Emprunts, 198xx provisions). */
    number: string;
    name: string;
    active: boolean;
    allocationRuleId: number | null;
    basis: AllocationBasis | null;
    purpose: AllocationPurpose | null;
    balance: number;
    owed: number;
    allocated: number;
    spent: number;
    transferred: number;
    regularised: number;
    backlog: number;
    negative: boolean;
    categoryIds: number[];
    /** The loans of the Emprunts GL, each with its own figures (empty for the other GLs). */
    parts: FundPart[];
}

/** A loan inside the Emprunts GL: owed, allocated and spent this month, what the GL holds for it, still owed. */
export interface FundPart {
    loanId: number;
    label: string;
    owed: number;
    allocated: number;
    spent: number;
    balance: number;
    backlog: number;
}

export interface CategoryLink {
    id: number;
    name: string;
    /** Fund that pays it by default; null = the owner's. */
    fundId: number | null;
}

export interface FundsOverview {
    /** The plan has fund_accounting; false: the history only, nothing shared out nor followed. */
    enabled: boolean;
    loansEnabled: boolean;
    month: string;
    /** GL number of the owner's (not a row): 10400. */
    ownerNumber: string;
    consolidated: number;
    reserved: number;
    /** The owner's fund: consolidated − reserved. */
    owner: number;
    /** Owed to the envelopes and not received yet ("reste à constituer"). */
    backlog: number;
    funds: Fund[];
    /** What each envelope should receive over the month (every plan; the only view of Basic). */
    plan: PlanLine[];
    categories: CategoryLink[];
    currency: string;
}

export interface FundEntry {
    id: number;
    date: string;
    kind: FundEntryKind;
    amount: number;
    /** Message key of the basis of an allocation (fund.basis.*). */
    basis: string | null;
    label: string;
    transactionId: number | null;
    peerName: string | null;
    withOwner: boolean;
    createdBy: string;
    createdAt: string;
}

/** null = the owner's fund. */
export interface FundTransferRequest {
    fromFundId: number | null;
    toFundId: number | null;
    amount: number | null;
    label: string | null;
}

export interface PlanLine {
    kind: "PAYROLL" | "TAX" | "LOAN" | "PROVISION";
    name: string;
    amount: number;
    /** Text key of how it is computed. */
    basis: string;
}

/** A line of the gaps register (information only); gap = actual − estimated. */
export interface GapLine {
    id: number;
    payslipId: number;
    payeeName: string;
    period: string;
    fundId: number;
    fundName: string;
    estimated: number;
    actual: number;
    gap: number;
    withheld: number;
    cancelled: boolean;
    createdAt: string;
}

/** Daily cash page: where the day's collections go. */
export interface DayView {
    date: string;
    validatedReceived: number;
    pendingReceived: number;
    funds: DayFund[];
    drivers: { driverId: number; name: string; received: number; validated: boolean; payroll: number; tax: number; rest: number }[];
    backlogBefore: number;
    /** how the collections are shared out (ADR SaaS-014) */
    mode: import("../settings/api").DistributionMode;
    currency: string;
}

export interface CompanyTaxItem {
    id: number;
    version: number;
    name: string;
    amount: number;
    periodicity: TaxPeriodicity;
    active: boolean;
    notes: string | null;
}

/**
 * Access to the envelopes (ADR SaaS-011 §4): open with fund_accounting; otherwise frozen (read only) when the
 * organisation used them under Standard (`history`, latest movement on `frozenOn`), locked when it never did.
 */
export interface FundsStatus {
    enabled: boolean;
    history: boolean;
    frozenOn: string | null;
}

/**
 * A GL in the daily cash split. `owed` = what the GL needs from the day = `allocated` (validated) + `pending` (what
 * the collections waiting would give) + `remaining` (still owed afterwards, carried to the next collections). The
 * owner's (`fundId` null): what is left. `parts`: the loans of the Emprunts GL.
 */
export interface DayFund {
    fundId: number | null;
    number: string;
    name: string;
    kind: FundKind | null;
    owed: number;
    allocated: number;
    pending: number;
    remaining: number;
    parts: DayPart[];
}

export interface DayPart {
    loanId: number;
    label: string;
    owed: number;
    allocated: number;
    pending: number;
    remaining: number;
}
