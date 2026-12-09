package org.gu.fms.server.dashboard;

import org.gu.fms.domain.collection.CalendarState;
import org.gu.fms.domain.collection.CollectionCalendar;
import org.gu.fms.domain.collection.CollectionPolicy;
import org.gu.fms.domain.collection.DriverBalance;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.driver.Driver.DriverStatus;
import org.gu.fms.domain.finance.*;
import org.gu.fms.domain.loan.*;
import org.gu.fms.domain.payroll.PayslipStatus;
import org.gu.fms.domain.report.OperatingResult;
import org.gu.fms.domain.report.TransactionTotal;
import org.gu.fms.domain.vehicle.VehicleStatus;
import org.gu.fms.server.collection.*;
import org.gu.fms.server.dashboard.api.DashboardView;
import org.gu.fms.server.driver.DriverAssignmentEntity;
import org.gu.fms.server.driver.DriverAssignmentRepository;
import org.gu.fms.server.driver.DriverEntity;
import org.gu.fms.server.driver.DriverRepository;
import org.gu.fms.server.finance.*;
import org.gu.fms.server.finance.api.TransactionView;
import org.gu.fms.server.loan.LoanService;
import org.gu.fms.server.loan.api.*;
import org.gu.fms.server.main.MaintenanceEventRepository;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.payroll.PayslipEntity;
import org.gu.fms.server.payroll.PayslipRepository;
import org.gu.fms.server.platform.security.AuthenticatedUser;
import org.gu.fms.server.settings.*;
import org.gu.fms.server.vehicle.VehicleEntity;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * Dashboard of a month (desktop DashboardService, ADR desktop-004 §5, enriched by ADR SaaS-007 and reworked by ADR
 * SaaS-008): collections and recovery, operating result, cash flow by nature, consolidated cash and accounts,
 * obligations (driver debts, loans, salaries and interventions to pay), fleet, contribution per vehicle and per
 * driver, twelve months of charts. Only the sections of the member's role are computed ({@link DashboardSection}).
 *
 * <p>Read in aggregates: the transactions of the twelve months come grouped by month, category, nature, direction and
 * vehicle; the payslips by month; the collections of the months before the one shown come from the validated daily
 * points (expected) and a sum of the collections (received), the calendar being computed only for the days after the
 * last validated point; the unpaid interventions in one query. Recomputed at each request.
 */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    static final int CHART_MONTHS = 12;
    static final int POINT_LOOKBACK_DAYS = 7;

    private final OrganizationService organisations;
    private final OperationsSettingsService operations;
    private final CollectionPolicyService policies;
    private final CollectionCalendarService calendar;
    private final FinancialTransactionRepository transactions;
    private final TransactionCategoryRepository categories;
    private final PayslipRepository payslips;
    private final FinancialAccountRepository accounts;
    private final Ledger ledger;
    private final DriverLedgerService driverLedger;
    private final LoanService loans;
    private final MaintenanceEventRepository events;
    private final VehicleRepository vehicles;
    private final DriverRepository drivers;
    private final DriverAssignmentRepository assignments;
    private final DailyPointService points;
    private final DailyPointRepository pointRows;
    private final CollectionEntryRepository collectionRows;
    private final ClosingService closings;
    private final TreasuryNames names;
    private final SettingsAccess access;

    public DashboardService(OrganizationService organisations, OperationsSettingsService operations,
                            CollectionPolicyService policies, CollectionCalendarService calendar,
                            FinancialTransactionRepository transactions, TransactionCategoryRepository categories,
                            PayslipRepository payslips, FinancialAccountRepository accounts, Ledger ledger,
                            DriverLedgerService driverLedger, LoanService loans, MaintenanceEventRepository events,
                            VehicleRepository vehicles, DriverRepository drivers,
                            DriverAssignmentRepository assignments, DailyPointService points,
                            DailyPointRepository pointRows, CollectionEntryRepository collectionRows,
                            ClosingService closings, TreasuryNames names, SettingsAccess access) {
        this.organisations = organisations;
        this.operations = operations;
        this.policies = policies;
        this.calendar = calendar;
        this.transactions = transactions;
        this.categories = categories;
        this.payslips = payslips;
        this.accounts = accounts;
        this.ledger = ledger;
        this.driverLedger = driverLedger;
        this.loans = loans;
        this.events = events;
        this.vehicles = vehicles;
        this.drivers = drivers;
        this.assignments = assignments;
        this.points = points;
        this.pointRows = pointRows;
        this.collectionRows = collectionRows;
        this.closings = closings;
        this.names = names;
        this.access = access;
    }

    /** @param monthText {@code yyyy-MM}; null or blank = the current month */
    public DashboardView load(String monthText) {
        OrganizationEntity org = organisations.current();
        LocalDate today = organisations.today(org);
        OperationsSettings ops = operations.current();
        YearMonth month = monthText == null || monthText.isBlank() ? YearMonth.from(today) : month(monthText);
        LocalDate from = month.atDay(1);
        LocalDate end = month.atEndOfMonth();
        LocalDate to = end.isAfter(today) ? today : end;
        if (to.isBefore(from)) {
            to = from;
        }
        Set<DashboardSection> sections = DashboardSection.of(AuthenticatedUser.current().role());
        boolean finance = sections.contains(DashboardSection.FINANCE);
        boolean perVehicle = sections.contains(DashboardSection.VEHICLES);

        Map<Long, DriverBalance> balances = sections.contains(DashboardSection.COLLECTIONS) || finance
                ? driverLedger.balances(org) : Map.of();

        DashboardView.Today todayFigures = sections.contains(DashboardSection.TODAY) ? today(org, today, ops) : null;

        DashboardView.Collections collections = null;
        List<DashboardView.DriverRow> driverRows = null;
        List<DashboardView.CollectionMonth> collectionMonths = null;
        if (sections.contains(DashboardSection.COLLECTIONS)) {
            CollectionPolicy policy = policies.current();
            CollectionCalendar.Month period = calendar.month(org, from, to);
            CollectionCalendar.Summary s = period.summary();
            collections = new DashboardView.Collections(s.expected(), s.received(), s.missing(), s.rateBp(),
                    policy.objective().basisPoints(), s.driversBelowObjective(), s.workedDays(), s.exemptDays(),
                    s.entries());
            driverRows = period.rows().stream().map(r -> {
                DriverBalance b = balances.get(r.driverId());
                return new DashboardView.DriverRow(r.driverId(), r.label(), r.expected(), r.received(), r.missing(),
                        r.rateBp(), r.belowObjective(), b == null ? 0 : debt(b));
            }).toList();
            collectionMonths = collectionMonths(org, month, today, s);
        }

        Map<Long, TransactionDirection> ways = new HashMap<>();
        Map<Long, String> categoryNames = new HashMap<>();
        Map<YearMonth, List<TransactionTotal>> totals = Map.of();
        if (finance || perVehicle) {
            for (TransactionCategoryEntity c : categories.findByOrganisationIdOrderByDirectionAscSystemDescNameAsc(org.getId())) {
                ways.put(c.getId(), c.getDirection());
                categoryNames.put(c.getId(), c.getName());
            }
            totals = totals(org, finance ? month.minusMonths(CHART_MONTHS - 1L).atDay(1) : from, end);
        }
        List<TransactionTotal> shown = totals.getOrDefault(month, List.of());

        DashboardView.Result result = null;
        DashboardView.CashFlow cashFlow = null;
        DashboardView.Obligations obligations = null;
        DashboardView.PayrollFigures payroll = null;
        List<DashboardView.Breakdown> revenue = null;
        List<DashboardView.Breakdown> expenses = null;
        List<DashboardView.FinanceMonth> financeMonths = null;
        List<TransactionView> recent = null;
        Integer transactionCount = null;
        if (finance) {
            Map<YearMonth, long[]> payrollCost = payrollCost(org, month.minusMonths(CHART_MONTHS - 1L), month);
            long[] cost = payrollCost.getOrDefault(month, new long[2]);
            OperatingResult operating = OperatingResult.ofTotals(shown, ways, cost[0], cost[1]);
            result = DashboardFigures.result(operating, DashboardFigures.financialCharges(shown, ways));
            cashFlow = DashboardFigures.cashFlow(shown, ways);
            revenue = DashboardFigures.breakdown(shown, ways, categoryNames, TransactionDirection.INFLOW, 0);
            expenses = DashboardFigures.breakdown(shown, ways, categoryNames, TransactionDirection.OUTFLOW,
                    operating.payrollCost());
            financeMonths = financeMonths(month, totals, payrollCost, ways);
            obligations = obligations(org, balances);
            payroll = access.roleCanEdit(ModuleArea.PAYROLL) ? payroll(org, ops, today) : null;
            TreasuryNames.Names n = names.load(org.getId());
            recent = transactions.findTop8ByOrganisationIdAndDateBetweenOrderByDateDescIdDesc(org.getId(), from, end)
                    .stream().map(t -> TransactionService.view(t, n, org)).toList();
            transactionCount = (int) transactions.countByOrganisationIdAndDateBetween(org.getId(), from, end);
        }

        DashboardView.Cash cash = sections.contains(DashboardSection.ACCOUNTS) ? cash(org, from, to) : null;

        DashboardView.Fleet fleet = null;
        List<DashboardView.VehicleRow> vehicleRows = null;
        if (sections.contains(DashboardSection.FLEET) || perVehicle) {
            Map<Long, String> registrations = new LinkedHashMap<>();
            List<Long> fleetIds = new ArrayList<>();
            int inService = 0;
            int broken = 0;
            int unavailable = 0;
            for (VehicleEntity v : vehicles.findByOrganisationIdOrderByRegistrationAsc(org.getId())) {
                registrations.put(v.getId(), v.getRegistration());
                if (v.getStatus() == VehicleStatus.SOLD || v.getStatus() == VehicleStatus.INACTIVE) {
                    continue;
                }
                fleetIds.add(v.getId());
                switch (v.getStatus()) {
                    case ACTIVE -> inService++;
                    case UNDER_MAINTENANCE, IMMOBILISED -> broken++;
                    default -> unavailable++;
                }
            }
            if (sections.contains(DashboardSection.FLEET)) {
                int activeDrivers = 0;
                for (DriverEntity d : drivers.findByOrganisationIdOrderByLastNameAscFirstNameAsc(org.getId())) {
                    if (d.getStatus() == DriverStatus.ACTIVE) {
                        activeDrivers++;
                    }
                }
                int assigned = (int) assignments.findActiveOn(org.getId(), today).stream()
                        .map(DriverAssignmentEntity::getDriverId).distinct().count();
                fleet = new DashboardView.Fleet(fleetIds.size(), inService, broken, unavailable, activeDrivers,
                        assigned);
            }
            if (perVehicle) {
                vehicleRows = DashboardFigures.vehicles(shown, ways, registrations, fleetIds);
            }
        }

        return new DashboardView(month.toString(), from, to, today, ops.startDate(),
                DashboardSection.ordered(sections), todayFigures, collections, driverRows, collectionMonths, result,
                cashFlow, obligations, payroll, revenue, expenses, financeMonths, recent, transactionCount, cash, fleet,
                vehicleRows, org.getCurrency());
    }

    /** What a driver owes today, all rubrics (a surplus lowers it; never below zero). */
    static long debt(DriverBalance b) {
        return Math.max(0, b.shortageDue().minor() + b.advanceDue().minor() + b.otherDebtDue().minor());
    }

    private DashboardView.Today today(OrganizationEntity org, LocalDate today, OperationsSettings ops) {
        CollectionCalendar.Summary s = calendar.month(org, today, today).summary();
        int pending = 0;
        if (ops.started()) {
            LocalDate from = today.minusDays(POINT_LOOKBACK_DAYS);
            if (from.isBefore(ops.startDate())) {
                from = ops.startDate();
            }
            LocalDate to = today.minusDays(1);
            if (!to.isBefore(from)) {
                pending = points.pendingByDay(org, from, to).values().stream().mapToInt(Integer::intValue).sum();
            }
        }
        return new DashboardView.Today(s.expected(), s.received(), s.entries(), pending, closings.delays(org).size());
    }

    private DashboardView.Cash cash(OrganizationEntity org, LocalDate from, LocalDate to) {
        List<DashboardView.AccountRow> rows = new ArrayList<>();
        Map<Long, Long> current = ledger.balances(org);
        long consolidated = 0;
        long opening = 0;
        long closing = 0;
        for (FinancialAccountEntity a : accounts.findByOrganisationIdOrderByIdAsc(org.getId())) {
            long balance = current.getOrDefault(a.getId(), a.getOpeningBalance());
            rows.add(new DashboardView.AccountRow(a.getId(), a.getName(), a.getType(), balance,
                    a.isIncludedInConsolidated(), a.isActive()));
            if (a.isActive() && a.isIncludedInConsolidated()) {
                consolidated += balance;
                opening += a.getOpeningDate().isAfter(from) ? 0 : ledger.balanceAt(org, a, from.minusDays(1));
                closing += a.getOpeningDate().isAfter(to) ? 0 : ledger.balanceAt(org, a, to);
            }
        }
        return new DashboardView.Cash(consolidated, opening, closing, List.copyOf(rows));
    }

    private DashboardView.Obligations obligations(OrganizationEntity org, Map<Long, DriverBalance> balances) {
        long shortages = 0;
        long advances = 0;
        long others = 0;
        int inDebt = 0;
        for (DriverBalance b : balances.values()) {
            shortages += Math.max(0, b.shortageDue().minor());
            advances += Math.max(0, b.advanceDue().minor());
            others += Math.max(0, b.otherDebtDue().minor());
            if (debt(b) > 0) {
                inDebt++;
            }
        }
        // loans keep the one definition of overdue and due soon (LoanService); an organisation has few of them
        LoansView l = loans.list();
        LocalDate nextDate = null;
        Long nextAmount = null;
        for (LoanView v : l.rows()) {
            if (v.nextDue() != null && v.status() == LoanStatus.ACTIVE
                    && (nextDate == null || v.nextDue().dueDate().isBefore(nextDate))) {
                nextDate = v.nextDue().dueDate();
                nextAmount = v.nextDue().total();
            }
        }
        Object[] unpaid = first(events.unpaid(org.getId()));
        return new DashboardView.Obligations(shortages, advances, others, inDebt, l.active(), l.outstanding(),
                l.overdueCount(), l.overdueAmount(), l.dueSoonCount(), l.dueSoonAmount(), nextDate, nextAmount,
                (int) n(unpaid[0]), n(unpaid[1]));
    }

    private DashboardView.PayrollFigures payroll(OrganizationEntity org, OperationsSettings ops, LocalDate today) {
        int validated = 0;
        long toPay = 0;
        for (PayslipEntity p : payslips.findByOrganisationIdAndStatus(org.getId(), PayslipStatus.VALIDATED)) {
            validated++;
            toPay += p.getNetPayable();
        }
        YearMonth currentMonth = YearMonth.from(today);
        int drafts = (int) payslips.findByOrganisationIdAndStatus(org.getId(), PayslipStatus.DRAFT).stream()
                .filter(p -> p.getPeriod().isBefore(currentMonth)).count();
        YearMonth first = ops.firstPayrollMonth();
        return new DashboardView.PayrollFigures(validated, toPay, drafts, first == null ? null : first.toString());
    }

    /** Transaction totals of [from, to] grouped by the database, per month. */
    private Map<YearMonth, List<TransactionTotal>> totals(OrganizationEntity org, LocalDate from, LocalDate to) {
        Map<YearMonth, List<TransactionTotal>> byMonth = new HashMap<>();
        for (Object[] row : transactions.monthlyTotals(org.getId(), from, to)) {
            YearMonth m = YearMonth.from(LocalDate.ofEpochDay(n(row[0])));
            Long vehicle = row[4] == null ? null : n(row[4]);
            byMonth.computeIfAbsent(m, _ -> new ArrayList<>()).add(new TransactionTotal(n(row[1]),
                    TransactionNature.valueOf((String) row[2]), TransactionDirection.valueOf((String) row[3]), vehicle,
                    n(row[5])));
        }
        return byMonth;
    }

    /** Employer cost and shortages recovered of the validated or paid payslips, per month of [first, last]. */
    private Map<YearMonth, long[]> payrollCost(OrganizationEntity org, YearMonth first, YearMonth last) {
        Map<YearMonth, long[]> byMonth = new HashMap<>();
        for (Object[] row : payslips.costByMonth(org.getId(), first.atDay(1), last.atDay(1))) {
            byMonth.put(YearMonth.from(LocalDate.ofEpochDay(n(row[0]))), new long[] {n(row[1]), n(row[2])});
        }
        return byMonth;
    }

    /** The twelve months ending with {@code last}: operating result and cash flow per month. */
    static List<DashboardView.FinanceMonth> financeMonths(YearMonth last, Map<YearMonth, List<TransactionTotal>> totals,
                                                          Map<YearMonth, long[]> payrollCost,
                                                          Map<Long, TransactionDirection> ways) {
        List<DashboardView.FinanceMonth> months = new ArrayList<>();
        for (YearMonth m = last.minusMonths(CHART_MONTHS - 1L); !m.isAfter(last); m = m.plusMonths(1)) {
            List<TransactionTotal> t = totals.getOrDefault(m, List.of());
            long[] cost = payrollCost.getOrDefault(m, new long[2]);
            OperatingResult r = OperatingResult.ofTotals(t, ways, cost[0], cost[1]);
            DashboardView.CashFlow flow = DashboardFigures.cashFlow(t, ways);
            months.add(new DashboardView.FinanceMonth(m.toString(), r.totalRevenue(), r.charges(), r.result(),
                    flow.inflows(), flow.outflows()));
        }
        return List.copyOf(months);
    }

    /**
     * The twelve months of collections ending with {@code shown}. The month shown is the calendar's summary. Before
     * it: received = sum of the collections; expected = the validated daily points, plus the calendar's expected for
     * the days after the last validated point (a day left unpointed before it counts no expected: the daily points
     * and the closings flag it).
     */
    private List<DashboardView.CollectionMonth> collectionMonths(OrganizationEntity org, YearMonth shown,
                                                                 LocalDate today, CollectionCalendar.Summary current) {
        YearMonth first = shown.minusMonths(CHART_MONTHS - 1L);
        Map<YearMonth, long[]> acc = new LinkedHashMap<>();
        for (YearMonth m = first; !m.isAfter(shown); m = m.plusMonths(1)) {
            acc.put(m, new long[2]);
        }
        LocalDate from = first.atDay(1);
        LocalDate before = shown.atDay(1).minusDays(1);
        LocalDate last = before.isAfter(today) ? today : before;
        if (!last.isBefore(from)) {
            for (Object[] row : pointRows.expectedByMonth(org.getId(), from, last)) {
                add(acc, row, 0);
            }
            for (Object[] row : collectionRows.receivedByMonth(org.getId(), from, last)) {
                add(acc, row, 1);
            }
            Long lastPoint = pointRows.lastDate(org.getId());
            LocalDate unpointed = lastPoint == null ? from : LocalDate.ofEpochDay(lastPoint + 1);
            if (unpointed.isBefore(from)) {
                unpointed = from;
            }
            if (!unpointed.isAfter(last)) {
                for (CollectionCalendar.DriverRow row : calendar.month(org, unpointed, last).rows()) {
                    for (CollectionCalendar.Cell c : row.cells()) {
                        if (c.state() != CalendarState.PENDING && !c.date().isAfter(today)) {
                            acc.get(YearMonth.from(c.date()))[0] += c.expected();
                        }
                    }
                }
            }
        }
        acc.put(shown, new long[] {current.expected(), current.received()});
        List<DashboardView.CollectionMonth> months = new ArrayList<>();
        acc.forEach((m, v) -> months.add(new DashboardView.CollectionMonth(m.toString(), v[0], v[1])));
        return List.copyOf(months);
    }

    private static void add(Map<YearMonth, long[]> acc, Object[] row, int index) {
        long[] v = acc.get(YearMonth.from(LocalDate.ofEpochDay(n(row[0]))));
        if (v != null) {
            v[index] += n(row[1]);
        }
    }

    private static Object[] first(List<Object[]> rows) {
        return rows.isEmpty() ? new Object[] {0L, 0L} : rows.getFirst();
    }

    private static long n(Object value) {
        return value == null ? 0 : ((Number) value).longValue();
    }

    static YearMonth month(String text) {
        try {
            return YearMonth.parse(text.trim());
        } catch (DateTimeParseException e) {
            throw ValidationException.of(FieldError.of("month", "validation.month"));
        }
    }
}
