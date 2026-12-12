/** Mirrors of the server's payroll views (payroll/api). Amounts are minor units of `currency`. */
import type { PayScheme } from "../drivers/types";

export const PAYSLIP_STATUSES = ["DRAFT", "VALIDATED", "PAID", "CANCELLED"] as const;
export type PayslipStatus = (typeof PAYSLIP_STATUSES)[number];

export interface PayslipLine {
    code: string;
    name: string;
    group: "CNSS" | "CAMU" | "PAYROLL_TAX" | "OTHER";
    payer: "EMPLOYEE" | "EMPLOYER";
    base: number;
    rateBp: number;
    amount: number;
}

export interface Payslip {
    id: number;
    version: number;
    /** yyyy-MM */
    period: string;
    /** The payee: a driver (driverId) or another employee (employeeId), one of the two. */
    driverId: number | null;
    employeeId: number | null;
    payeeName: string;
    /** Job of an employee, null for a driver. */
    jobTitle: string | null;
    payScheme: PayScheme;
    commissionBp: number | null;
    fixedSalary: number | null;
    /** Days paid in fixed salary out of monthDays (pro rata in the month of the start date or of the hiring). */
    fixedDays: number;
    monthDays: number;
    collectionsBase: number;
    fixedPart: number;
    commission: number;
    adjustment: number;
    adjustmentReason: string | null;
    gross: number;
    employeeContributions: number;
    its: number;
    itsParts: number;
    netBeforeRecoveries: number;
    advanceRecovered: number;
    shortageRecovered: number;
    otherDebtRecovered: number;
    recoveryNote: string | null;
    netPayable: number;
    employerCharges: number;
    employerCost: number;
    status: PayslipStatus;
    validatedBy: string | null;
    validatedAt: string | null;
    paidDate: string | null;
    accountId: number | null;
    accountName: string | null;
    paymentReference: string | null;
    transactionId: number | null;
    cancelReason: string | null;
    lines: PayslipLine[];
    /** Draft only: the proposed recoveries (a recovery can only be lowered). */
    maxAdvance: number | null;
    maxShortage: number | null;
    maxOtherDebt: number | null;
    /** What the driver owes today (zero for an employee). */
    debts: { shortage: number; advance: number; otherDebt: number };
    warnings: string[];
    currency: string;
}

export interface PayrollTotals {
    drafts: number;
    validated: number;
    paid: number;
    cancelled: number;
    gross: number;
    employeeContributions: number;
    its: number;
    recoveries: number;
    netPayable: number;
    employerCharges: number;
    employerCost: number;
    paidAmount: number;
    toPay: number;
}

export interface Payroll {
    period: string;
    firstMonth: string | null;
    preparable: boolean;
    rows: Payslip[];
    totals: PayrollTotals;
    currency: string;
}

export interface PayslipRequest {
    version: number;
    adjustment: number | null;
    adjustmentReason: string | null;
    advanceRecovered: number | null;
    shortageRecovered: number | null;
    otherDebtRecovered: number | null;
    recoveryNote: string | null;
}

export interface SalaryPaymentRequest {
    accountId: number | null;
    date: string | null;
    reference: string | null;
}

export interface AdvanceRequest {
    driverId: number | null;
    accountId: number | null;
    date: string | null;
    amount: number | null;
    label: string | null;
}
