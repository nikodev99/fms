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
import org.gu.fms.domain.maintenance.MaintenanceEvent;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.payroll.Payslip;
import org.gu.fms.domain.payroll.PayslipStatus;
import org.gu.fms.domain.report.OperatingResult;
import org.gu.fms.domain.vehicle.VehicleStatus;
import org.gu.fms.server.collection.CollectionCalendarService;
import org.gu.fms.server.collection.DailyPointService;
import org.gu.fms.server.collection.DriverLedgerService;
import org.gu.fms.server.dashboard.api.DashboardView;
import org.gu.fms.server.driver.DriverAssignmentEntity;
import org.gu.fms.server.driver.DriverAssignmentRepository;
import org.gu.fms.server.driver.DriverEntity;
import org.gu.fms.server.driver.DriverRepository;
import org.gu.fms.server.finance.*;
import org.gu.fms.server.finance.api.TransactionView;
import org.gu.fms.server.loan.LoanService;
import org.gu.fms.server.loan.api.*;
import org.gu.fms.server.main.MaintenanceEventEntity;
import org.gu.fms.server.main.MaintenanceEventRepository;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.payroll.PayslipEntity;
import org.gu.fms.server.payroll.PayslipRepository;
import org.gu.fms.server.settings.*;
import org.gu.fms.server.vehicle.VehicleEntity;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Dashboard (desktop DashboardService, ADR desktop-004 §5, enriched by ADR SaaS-007): collections and recovery,
 * operating result, cash flow by nature, consolidated cash and accounts, obligations (driver debts, loans, salaries
 * and interventions to pay), fleet, contribution per vehicle and per driver, twelve months of charts. Recomputed at
 * each request; every member reads it (the payroll figures only for the roles that read the payroll).
 */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    static final int CHART_MONTHS = 12;
    static final int RECENT = 8;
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
        this.closings = closings;
        this.names = names;
        this.access = access;
    }

    /** @param monthText {@code yyyy-MM}; null or blank = since the start date */
    public DashboardView load(String monthText) {
        OrganizationEntity org = organisations.current();
        CurrencyUnit currency = org.currencyUnit();
        LocalDate today = organisations.today(org);
        OperationsSettings ops = operations.current();
        YearMonth month = monthText == null || monthText.isBlank() ? null : month(monthText);
        LocalDate from = month != null ? month.atDay(1) : firstDay(ops, today);
        LocalDate end = month != null ? month.atEndOfMonth() : today;
        LocalDate to = end.isAfter(today) ? today : end;
        if (to.isBefore(from)) {
            to = from;
        }
        Map<Long, TransactionDirection> ways = new HashMap<>();
        Map<Long, String> categoryNames = new HashMap<>();
        for (TransactionCategoryEntity c : categories.findByOrganisationIdOrderByDirectionAscSystemDescNameAsc(org.getId())) {
            ways.put(c.getId(), c.getDirection());
            categoryNames.put(c.getId(), c.getName());
        }
        List<FinancialTransactionEntity> entities = transactions.findByOrganisationIdAndDateBetweenOrderByDateDescIdDesc(
                org.getId(), from, end);
        List<FinancialTransaction> txs = entities.stream().map(t -> t.toDomain(currency)).toList();
        List<Payslip> slips = payslips.findByOrganisationIdAndPeriodBetweenOrderByPeriodAscIdAsc(org.getId(),
                        YearMonth.from(from).atDay(1), YearMonth.from(end).atDay(1)).stream()
                .map(p -> p.toDomain(currency, List.of())).toList();
        OperatingResult operating = OperatingResult.of(txs, ways, slips);

        CollectionPolicy policy = policies.current();
        CollectionCalendar.Month period = calendar.month(org, from, to);
        CollectionCalendar.Summary s = period.summary();
        DashboardView.Collections collections = new DashboardView.Collections(s.expected(), s.received(), s.missing(),
                s.rateBp(), policy.objective().basisPoints(), s.driversBelowObjective(), s.workedDays(),
                s.exemptDays(), s.entries());

        Map<Long, DriverBalance> balances = driverLedger.balances(org);
        List<DashboardView.DriverRow> driverRows = period.rows().stream().map(r -> {
            DriverBalance b = balances.get(r.driverId());
            return new DashboardView.DriverRow(r.driverId(), r.label(), r.expected(), r.received(), r.missing(),
                    r.rateBp(), r.belowObjective(), b == null ? 0 : debt(b));
        }).toList();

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
        int activeDrivers = 0;
        for (DriverEntity d : drivers.findByOrganisationIdOrderByLastNameAscFirstNameAsc(org.getId())) {
            if (d.getStatus() == DriverStatus.ACTIVE) {
                activeDrivers++;
            }
        }
        int assigned = (int) assignments.findActiveOn(org.getId(), today).stream()
                .map(DriverAssignmentEntity::getDriverId).distinct().count();
        DashboardView.Fleet fleet = new DashboardView.Fleet(fleetIds.size(), inService, broken, unavailable,
                activeDrivers, assigned);

        TreasuryNames.Names n = names.load(org.getId());
        List<DashboardView.AccountRow> accountRows = new ArrayList<>();
        Map<Long, Long> current = ledger.balances(org);
        long consolidated = 0;
        long opening = 0;
        long closing = 0;
        for (FinancialAccountEntity a : accounts.findByOrganisationIdOrderByIdAsc(org.getId())) {
            long balance = current.getOrDefault(a.getId(), a.getOpeningBalance());
            accountRows.add(new DashboardView.AccountRow(a.getId(), a.getName(), a.getType(), balance,
                    a.isIncludedInConsolidated(), a.isActive()));
            if (a.isActive() && a.isIncludedInConsolidated()) {
                consolidated += balance;
                opening += a.getOpeningDate().isAfter(from) ? 0 : ledger.balanceAt(org, a, from.minusDays(1));
                closing += a.getOpeningDate().isAfter(to) ? 0 : ledger.balanceAt(org, a, to);
            }
        }
        DashboardView.Cash cash = new DashboardView.Cash(consolidated, opening, closing, List.copyOf(accountRows));

        DashboardView.Obligations obligations = obligations(org, balances);
        DashboardView.PayrollFigures payroll = access.roleCanEdit(ModuleArea.PAYROLL) ? payroll(org, ops, today) : null;

        List<DashboardView.MonthPoint> months = months(org, month == null ? YearMonth.from(today) : month, today,
                ways);
        List<TransactionView> recent = entities.stream().limit(RECENT)
                .map(t -> TransactionService.view(t, n, org)).toList();

        return new DashboardView(month == null ? null : month.toString(), from, to, today, ops.startDate(),
                today(org, today, ops), collections,
                DashboardFigures.result(operating, DashboardFigures.financialCharges(txs, ways)),
                DashboardFigures.cashFlow(txs, ways), cash, obligations, payroll, fleet,
                DashboardFigures.breakdown(txs, ways, categoryNames, TransactionDirection.INFLOW),
                DashboardFigures.breakdown(txs, ways, categoryNames, TransactionDirection.OUTFLOW),
                DashboardFigures.vehicles(txs, ways, registrations, fleetIds), driverRows, months, recent,
                entities.size(), org.getCurrency());
    }

    /** What a driver owes today, all rubrics (a surplus lowers it; never below zero). */
    static long debt(DriverBalance b) {
        return Math.max(0, b.shortageDue().minor() + b.advanceDue().minor() + b.otherDebtDue().minor());
    }

    private LocalDate firstDay(OperationsSettings ops, LocalDate today) {
        if (ops.startDate() != null && !ops.startDate().isAfter(today)) {
            return ops.startDate();
        }
        return today;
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
        Map<Long, Long> paid = new HashMap<>();
        for (Object[] row : transactions.paidBySource(org.getId(), TransactionSource.MAINTENANCE.name())) {
            paid.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        int unpaid = 0;
        long unpaidAmount = 0;
        for (MaintenanceEventEntity e : events.findByOrganisationIdOrderByDateDescIdDesc(org.getId())) {
            if (e.getStatus() != MaintenanceEvent.MaintenanceEventStatus.RECORDED) {
                continue;
            }
            long due = e.getCost() - paid.getOrDefault(e.getId(), 0L);
            if (due > 0) {
                unpaid++;
                unpaidAmount += due;
            }
        }
        return new DashboardView.Obligations(shortages, advances, others, inDebt, l.active(), l.outstanding(),
                l.overdueCount(), l.overdueAmount(), l.dueSoonCount(), l.dueSoonAmount(), nextDate, nextAmount,
                unpaid, unpaidAmount);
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

    /** The twelve months ending with {@code last}: collections, operating result and cash flow per month. */
    private List<DashboardView.MonthPoint> months(OrganizationEntity org, YearMonth last, LocalDate today,
                                                  Map<Long, TransactionDirection> ways) {
        CurrencyUnit currency = org.currencyUnit();
        YearMonth first = last.minusMonths(CHART_MONTHS - 1L);
        LocalDate from = first.atDay(1);
        LocalDate to = last.atEndOfMonth().isAfter(today) ? today : last.atEndOfMonth();
        Map<YearMonth, long[]> collected = new LinkedHashMap<>();
        for (YearMonth m = first; !m.isAfter(last); m = m.plusMonths(1)) {
            collected.put(m, new long[2]);
        }
        if (!to.isBefore(from)) {
            for (CollectionCalendar.DriverRow row : calendar.month(org, from, to).rows()) {
                for (CollectionCalendar.Cell c : row.cells()) {
                    long[] acc = collected.get(YearMonth.from(c.date()));
                    if (acc == null || c.date().isAfter(today)) {
                        continue;
                    }
                    if (c.state() != CalendarState.PENDING) {
                        acc[0] += c.expected();
                    }
                    acc[1] += c.received();
                }
            }
        }
        Map<YearMonth, List<FinancialTransaction>> txByMonth = transactions
                .findByOrganisationIdAndDateBetweenOrderByDateDescIdDesc(org.getId(), from, last.atEndOfMonth())
                .stream().map(t -> t.toDomain(currency))
                .collect(Collectors.groupingBy(t -> YearMonth.from(t.date())));
        Map<YearMonth, List<Payslip>> slipsByMonth = payslips.findByOrganisationIdAndPeriodBetweenOrderByPeriodAscIdAsc(
                        org.getId(), from, last.atDay(1)).stream().map(p -> p.toDomain(currency, List.of()))
                .collect(Collectors.groupingBy(Payslip::period));
        List<DashboardView.MonthPoint> points = new ArrayList<>();
        collected.forEach((m, acc) -> {
            List<FinancialTransaction> txs = txByMonth.getOrDefault(m, List.of());
            OperatingResult r = OperatingResult.of(txs, ways, slipsByMonth.getOrDefault(m, List.of()));
            DashboardView.CashFlow flow = DashboardFigures.cashFlow(txs, ways);
            points.add(new DashboardView.MonthPoint(m.toString(), acc[0], acc[1], r.totalRevenue(), r.charges(),
                    r.result(), flow.inflows(), flow.outflows()));
        });
        return List.copyOf(points);
    }

    static YearMonth month(String text) {
        try {
            return YearMonth.parse(text.trim());
        } catch (DateTimeParseException e) {
            throw ValidationException.of(FieldError.of("month", "validation.month"));
        }
    }
}
