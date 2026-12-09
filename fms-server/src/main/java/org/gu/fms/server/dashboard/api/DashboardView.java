package org.gu.fms.server.dashboard.api;

import org.gu.fms.domain.finance.AccountType;
import org.gu.fms.domain.finance.TransactionNature;
import org.gu.fms.server.dashboard.DashboardSection;
import org.gu.fms.server.finance.api.TransactionView;

import java.time.LocalDate;
import java.util.List;

/**
 * Dashboard of a month, every figure computed by the server in minor units of {@code currency}. Organised around the
 * owner's questions (instructions §23): what the fleet generated ({@link Collections}, {@link Result}), what it cost
 * ({@link Result}, {@link Breakdown}), what money there really is ({@link Cash}, {@link CashFlow}) next to what is
 * owed ({@link Obligations}), and who contributes ({@link VehicleRow}, {@link DriverRow}). Only the
 * {@link DashboardSection sections} of the member's role are filled; the others are null.
 *
 * @param month    the month shown ({@code yyyy-MM})
 * @param to       last day counted (today for the current month)
 * @param payroll  null when the member's role does not read the payroll
 */
public record DashboardView(String month, LocalDate from, LocalDate to, LocalDate today, LocalDate startDate,
                            List<DashboardSection> sections,
                            Today todayFigures,
                            Collections collections, List<DriverRow> drivers, List<CollectionMonth> collectionMonths,
                            Result result, CashFlow cashFlow, Obligations obligations, PayrollFigures payroll,
                            List<Breakdown> revenueByCategory, List<Breakdown> expensesByCategory,
                            List<FinanceMonth> financeMonths, List<TransactionView> recent, Integer transactionCount,
                            Cash cash, Fleet fleet, List<VehicleRow> vehicles, String currency) {

    /** The cash desk today: collections, pending daily points and closings late. */
    public record Today(long expected, long received, int entries, int pendingPoints, int lateClosings) {
    }

    /** Collections of the month (shared CollectionCalendar). {@code rateBp} null when nothing was expected. */
    public record Collections(long expected, long received, long missing, Long rateBp, long objectiveBp,
                              int driversBelowObjective, int workedDays, int exemptDays, int entries) {
    }

    /**
     * Operating result (shared OperatingResult, desktop ADR-004 §5): operating revenue (reversals deducted) +
     * shortages recovered on salaries − operating expenses − employer cost of the validated or paid payslips.
     * Financing, investment, financial charges, transfers and driver accounts are outside it.
     *
     * @param marginBp result ÷ total revenue, null without revenue
     */
    public record Result(long revenue, long shortageRecovered, long totalRevenue, long operatingExpenses,
                         long payrollCost, long charges, long result, Long marginBp, long financialCharges) {
    }

    /**
     * Money that really came in and went out during the month, by nature (internal transfers excluded): the
     * difference between a profit and the cash it brings.
     */
    public record CashFlow(long inflows, long outflows, long net, List<NatureFlow> natures) {
    }

    public record NatureFlow(TransactionNature nature, long inflows, long outflows, long net) {
    }

    /** Balances: consolidated at the start and at the end of the month, and every account today. */
    public record Cash(long consolidated, long openingConsolidated, long closingConsolidated, List<AccountRow> accounts) {
    }

    public record AccountRow(Long id, String name, AccountType type, long balance, boolean included, boolean active) {
    }

    /**
     * What is owed today, next to the cash: driver debts (owed TO the business), loans, unpaid interventions.
     *
     * @param loanNextDue next instalment still due (date and amount), null without one
     */
    public record Obligations(long driverShortages, long driverAdvances, long driverOtherDebts, int driversInDebt,
                              int activeLoans, long loanOutstanding, int loanOverdueCount, long loanOverdueAmount,
                              int loanDueSoonCount, long loanDueSoonAmount, LocalDate loanNextDueDate,
                              Long loanNextDueAmount, int unpaidInterventions, long unpaidInterventionsAmount) {
    }

    /** Payroll still open: validated payslips not paid, drafts of past months. */
    public record PayrollFigures(int validatedUnpaid, long toPay, int drafts, String firstMonth) {
    }

    public record Fleet(int vehicles, int inService, int broken, int unavailable, int activeDrivers,
                        int assignedDrivers) {
    }

    /** What a {@link Breakdown} line stands for. */
    public enum BreakdownKind {
        /** An operating category ({@code categoryId}, {@code name}). */
        CATEGORY,
        /** Employer cost of the payslips (expenses side). */
        PAYROLL,
        /** The categories after the first six, together. */
        OTHERS
    }

    /** Amount of a line over the month (reversals deducted); {@code categoryId} and {@code name} only for a category. */
    public record Breakdown(BreakdownKind kind, Long categoryId, String name, long amount) {
    }

    /**
     * Operating contribution of a vehicle: operating revenue and expenses recorded on it. Salaries and the expenses
     * recorded without a vehicle are not shared out between vehicles (see the "not assigned" row, id null).
     */
    public record VehicleRow(Long vehicleId, String registration, long revenue, long expenses, long contribution) {
    }

    /** Collections of a driver over the month, and what he owes today. */
    public record DriverRow(Long driverId, String name, long expected, long received, long missing, Long rateBp,
                            boolean belowObjective, long debt) {
    }

    /** One month of the collections chart (the twelve months ending with the month shown). */
    public record CollectionMonth(String month, long expected, long received) {
    }

    /** One month of the finance charts (the twelve months ending with the month shown). */
    public record FinanceMonth(String month, long revenue, long charges, long result, long cashIn, long cashOut) {
    }
}
