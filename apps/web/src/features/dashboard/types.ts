/** Mirror of the server's DashboardView (dashboard/api). Every figure is computed by the server (minor units). */
import type { AccountType, Transaction, TransactionNature } from "../treasury/types";

export interface Dashboard {
    /** yyyy-MM; null = since the start date. */
    month: string | null;
    from: string;
    to: string;
    today: string;
    startDate: string | null;
    todayFigures: { expected: number; received: number; entries: number; pendingPoints: number; lateClosings: number };
    collections: {
        expected: number; received: number; missing: number; rateBp: number | null; objectiveBp: number;
        driversBelowObjective: number; workedDays: number; exemptDays: number; entries: number;
    };
    result: {
        revenue: number; shortageRecovered: number; totalRevenue: number; operatingExpenses: number; payrollCost: number;
        charges: number; result: number; marginBp: number | null; financialCharges: number;
    };
    cashFlow: { inflows: number; outflows: number; net: number;
        natures: { nature: TransactionNature; inflows: number; outflows: number; net: number }[] };
    cash: { consolidated: number; openingConsolidated: number; closingConsolidated: number;
        accounts: { id: number; name: string; type: AccountType; balance: number; included: boolean; active: boolean }[] };
    obligations: {
        driverShortages: number; driverAdvances: number; driverOtherDebts: number; driversInDebt: number;
        activeLoans: number; loanOutstanding: number; loanOverdueCount: number; loanOverdueAmount: number;
        loanDueSoonCount: number; loanDueSoonAmount: number; loanNextDueDate: string | null; loanNextDueAmount: number | null;
        unpaidInterventions: number; unpaidInterventionsAmount: number;
    };
    /** Null when the member's role does not read the payroll. */
    payroll: { validatedUnpaid: number; toPay: number; drafts: number; firstMonth: string | null } | null;
    fleet: { vehicles: number; inService: number; broken: number; unavailable: number; activeDrivers: number; assignedDrivers: number };
    revenueByCategory: { categoryId: number; name: string; amount: number }[];
    expensesByCategory: { categoryId: number; name: string; amount: number }[];
    /** vehicleId null: the operating entries recorded without a vehicle. */
    vehicles: { vehicleId: number | null; registration: string | null; revenue: number; expenses: number; contribution: number }[];
    drivers: { driverId: number; name: string; expected: number; received: number; missing: number; rateBp: number | null;
        belowObjective: boolean; debt: number }[];
    months: { month: string; expected: number; received: number; revenue: number; charges: number; result: number;
        cashIn: number; cashOut: number }[];
    recent: Transaction[];
    transactionCount: number;
    currency: string;
}
