/** Mirrors of the server's loan views (loan/api). Amounts are minor units of `currency`. */
export const LOAN_FREQUENCIES = ["MONTHLY", "QUARTERLY", "SEMIANNUAL", "ANNUAL"] as const;
export type LoanFrequency = (typeof LOAN_FREQUENCIES)[number];
export const LOAN_STATUSES = ["ACTIVE", "REPAID", "CANCELLED"] as const;
export type LoanStatus = (typeof LOAN_STATUSES)[number];
export const INSTALMENT_STATUSES = ["DUE", "PAID", "CANCELLED", "SETTLED_BEFORE_START"] as const;
export type InstalmentStatus = (typeof INSTALMENT_STATUSES)[number];

export interface Instalment {
    id: number;
    seq: number;
    dueDate: string;
    principal: number;
    interest: number;
    insurance: number;
    total: number;
    balanceAfter: number;
    status: InstalmentStatus;
    overdue: boolean;
    paidOn: string | null;
    accountId: number | null;
    accountName: string | null;
}

export interface Loan {
    id: number;
    version: number;
    lender: string;
    reference: string | null;
    purpose: string | null;
    label: string;
    principal: number;
    /** Nominal annual rate, percent. */
    annualRate: number;
    termCount: number;
    frequency: LoanFrequency;
    firstDueDate: string;
    insurancePerInstalment: number;
    bankInstalment: number | null;
    /** Fees and insurance withheld by the bank at disbursement, once; never added to the instalments. */
    upfrontFees: number;
    /** principal − upfrontFees: what the account received. */
    received: number;
    disbursementDate: string | null;
    disbursementAccountId: number | null;
    disbursementAccountName: string | null;
    disbursementTransactionId: number | null;
    feesTransactionId: number | null;
    status: LoanStatus;
    cancelReason: string | null;
    notes: string | null;
    vehicleIds: number[];
    registrations: string[];
    annuity: number;
    instalmentTotal: number;
    /** Real annual rate (percent) when the bank's instalment prevails. */
    impliedRate: number | null;
    totalInterest: number;
    totalInsurance: number;
    paidCount: number;
    settledCount: number;
    dueCount: number;
    overdueCount: number;
    overdueAmount: number;
    outstanding: number;
    nextDue: Instalment | null;
    termsLocked: boolean;
    /** Instalments still due before the start date (opening entry possible). */
    settleable: number;
    instalments: Instalment[];
    currency: string;
}

export interface Loans {
    rows: Loan[];
    active: number;
    outstanding: number;
    overdueCount: number;
    overdueAmount: number;
    dueSoonCount: number;
    dueSoonAmount: number;
    alertDays: number;
    currency: string;
}

export interface LoanRequest {
    version?: number;
    lender: string;
    reference: string | null;
    purpose: string | null;
    principal: number | null;
    annualRate: number | null;
    termCount: number | null;
    frequency: LoanFrequency | null;
    firstDueDate: string | null;
    insurancePerInstalment: number | null;
    bankInstalment: number | null;
    upfrontFees: number | null;
    disbursementDate: string | null;
    disbursementAccountId: number | null;
    notes: string | null;
    vehicleIds: number[];
}

export interface SchedulePreview {
    upfrontFees: number;
    /** principal − upfrontFees. */
    received: number;
    annuity: number;
    insurance: number;
    instalment: number;
    lastInstalment: number;
    totalInterest: number;
    totalInsurance: number;
    totalPaid: number;
    impliedRate: number | null;
    lines: { seq: number; dueDate: string; principal: number; interest: number; insurance: number; total: number; balanceAfter: number }[];
    currency: string;
}
