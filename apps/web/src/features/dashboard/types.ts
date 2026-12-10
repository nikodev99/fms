/** Mirror of the server's DashboardView (dashboard/api). Every figure is computed by the server (minor units). */
import type { AccountType, Transaction, TransactionNature } from "../treasury/types";

/** Parts of the dashboard; the server fills only those of the member's role (the others are null). */
export type DashboardSection = "TODAY" | "COLLECTIONS" | "FINANCE" | "ACCOUNTS" | "FLEET" | "VEHICLES" | "ALERTS";

export interface Breakdown {
    /** CATEGORY: an operating category; PAYROLL: employer cost of the payslips; OTHERS: past the first six. */
    kind: "CATEGORY" | "PAYROLL" | "OTHERS";
    categoryId: number | null;
    name: string | null;
    amount: number;
}

export interface Dashboard {
    /** yyyy-MM */
    month: string;
    from: string;
    to: string;
    today: string;
    startDate: string | null;
    sections: DashboardSection[];
    todayFigures: { expected: number; received: number; entries: number; pendingPoints: number; lateClosings: number } | null;
    collections: {
        expected: number; received: number; missing: number; rateBp: number | null; objectiveBp: number;
        driversBelowObjective: number; workedDays: number; exemptDays: number; entries: number;
    } | null;
    drivers: { driverId: number; name: string; expected: number; received: number; missing: number; rateBp: number | null;
        belowObjective: boolean; debt: number }[] | null;
    collectionMonths: { month: string; expected: number; received: number }[] | null;
    result: {
        revenue: number; shortageRecovered: number; totalRevenue: number; operatingExpenses: number; payrollCost: number;
        charges: number; result: number; marginBp: number | null; financialCharges: number;
    } | null;
    cashFlow: { inflows: number; outflows: number; net: number;
        natures: { nature: TransactionNature; inflows: number; outflows: number; net: number }[] } | null;
    obligations: {
        driverShortages: number; driverAdvances: number; driverOtherDebts: number; driversInDebt: number;
        activeLoans: number; loanOutstanding: number; loanOverdueCount: number; loanOverdueAmount: number;
        loanDueSoonCount: number; loanDueSoonAmount: number; loanNextDueDate: string | null; loanNextDueAmount: number | null;
        unpaidInterventions: number; unpaidInterventionsAmount: number;
    } | null;
    /** Null when the member's role does not read the payroll. */
    payroll: { validatedUnpaid: number; toPay: number; drafts: number; firstMonth: string | null } | null;
    /** At most six lines each, then "others"; the expenses include the employer cost of the payslips. */
    revenueByCategory: Breakdown[] | null;
    expensesByCategory: Breakdown[] | null;
    financeMonths: { month: string; revenue: number; charges: number; result: number; cashIn: number; cashOut: number }[] | null;
    recent: Transaction[] | null;
    transactionCount: number | null;
    cash: { consolidated: number; openingConsolidated: number; closingConsolidated: number;
        accounts: { id: number; name: string; type: AccountType; balance: number; included: boolean; active: boolean }[] } | null;
    fleet: { vehicles: number; inService: number; broken: number; unavailable: number; activeDrivers: number; assignedDrivers: number } | null;
    /** vehicleId null: the operating entries recorded without a vehicle. */
    vehicles: { vehicleId: number | null; registration: string | null; revenue: number; expenses: number; contribution: number }[] | null;
    currency: string;
}
