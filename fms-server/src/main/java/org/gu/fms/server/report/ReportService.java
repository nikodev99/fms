package org.gu.fms.server.report;

import org.gu.fms.domain.collection.CalendarState;
import org.gu.fms.domain.collection.CollectionCalendar;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.finance.OperationsSettings;
import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.domain.finance.TransactionNature;
import org.gu.fms.domain.loan.InstalmentStatus;
import org.gu.fms.domain.loan.LoanStatus;
import org.gu.fms.domain.payroll.PayslipStatus;
import org.gu.fms.domain.report.*;
import org.gu.fms.domain.vehicle.VehicleStatus;
import org.gu.fms.server.collection.CollectionCalendarService;
import org.gu.fms.server.collection.CollectionEntryRepository;
import org.gu.fms.server.collection.DailyPointRepository;
import org.gu.fms.server.finance.*;
import org.gu.fms.server.fund.FundService;
import org.gu.fms.server.loan.*;
import org.gu.fms.server.loan.api.InstalmentView;
import org.gu.fms.server.loan.api.LoanView;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.payroll.PayslipEntity;
import org.gu.fms.server.payroll.PayslipRepository;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.report.api.ReportViews;
import org.gu.fms.server.settings.*;
import org.gu.fms.server.subscription.FmsFeatures;
import org.gu.fms.server.vehicle.VehicleEntity;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Standard reports (ADR SaaS-009): true profit of each vehicle, drivers compared with regularity and projection,
 * this month against last year, simple cash forecast, loan statement. Read by the owner and the accountant
 * ({@link ModuleArea#FUNDS}), each with its feature; every figure is computed here from aggregates of the database.
 */
@Service
@Transactional(readOnly = true)
public class ReportService {

    static final int MAX_DAYS = 366;
    /** Days of collections used for the recovery rate of the forecast. */
    static final int RATE_DAYS = 90;
    /** Full months averaged for the usual expenses of the forecast. */
    static final int EXPENSE_MONTHS = 3;

    private final FinancialTransactionRepository transactions;
    private final TransactionCategoryRepository categories;
    private final PayslipRepository payslips;
    private final CollectionEntryRepository collections;
    private final DailyPointRepository points;
    private final CollectionCalendarService calendar;
    private final VehicleRepository vehicles;
    private final LoanRepository loans;
    private final LoanInstalmentRepository instalments;
    private final LoanService loanService;
    private final FinancialAccountRepository accounts;
    private final Ledger ledger;
    private final FundService funds;
    private final OperationsSettingsService operations;
    private final OrganizationService organisations;
    private final SettingsAccess access;

    public ReportService(FinancialTransactionRepository transactions, TransactionCategoryRepository categories,
                         PayslipRepository payslips, CollectionEntryRepository collections, DailyPointRepository points,
                         CollectionCalendarService calendar, VehicleRepository vehicles, LoanRepository loans,
                         LoanInstalmentRepository instalments, LoanService loanService,
                         FinancialAccountRepository accounts, Ledger ledger, FundService funds,
                         OperationsSettingsService operations, OrganizationService organisations,
                         SettingsAccess access) {
        this.transactions = transactions;
        this.categories = categories;
        this.payslips = payslips;
        this.collections = collections;
        this.points = points;
        this.calendar = calendar;
        this.vehicles = vehicles;
        this.loans = loans;
        this.instalments = instalments;
        this.loanService = loanService;
        this.accounts = accounts;
        this.ledger = ledger;
        this.funds = funds;
        this.operations = operations;
        this.organisations = organisations;
        this.access = access;
    }

    // ------------------------------------------------------------------ vehicles

    /** True profit of each vehicle over the months [from, to] (yyyy-MM). */
    public ReportViews.VehiclesReport vehicles(String fromText, String toText) {
        require(FmsFeatures.VEHICLE_PROFITABILITY);
        OrganizationEntity org = organisations.current();
        YearMonth from = month("from", fromText);
        YearMonth to = month("to", toText);
        if (to.isBefore(from)) {
            throw ValidationException.of(FieldError.of("to", "report.period.order"));
        }
        Map<Long, TransactionDirection> ways = ways(org);
        Map<Long, long[]> period = vehicleFigures(org, from, to, ways);
        OperationsSettings ops = operations.current();
        YearMonth start = ops.startDate() == null ? from : YearMonth.from(ops.startDate());
        Map<Long, long[]> lifetime = vehicleFigures(org, start.isAfter(to) ? to : start, to, ways);
        List<VehicleProfitability.Row> rows = new ArrayList<>();
        for (VehicleEntity v : vehicles.findByOrganisationIdOrderByRegistrationAsc(org.getId())) {
            long[] p = period.get(v.getId());
            long[] l = lifetime.getOrDefault(v.getId(), new long[7]);
            boolean shown = p != null || (v.getStatus() != VehicleStatus.SOLD
                    && v.getStatus() != VehicleStatus.INACTIVE);
            if (!shown) {
                continue;
            }
            long[] f = p == null ? new long[7] : p;
            rows.add(VehicleProfitability.of(new VehicleProfitability.Input(v.getId(), v.getRegistration(), f[0], f[1],
                    f[2], f[3], f[4], f[5], profit(l), v.getPurchasePrice())));
        }
        rows.sort((a, b) -> Long.compare(b.profit(), a.profit()));
        long revenue = 0;
        long profit = 0;
        for (VehicleProfitability.Row r : rows) {
            revenue += r.revenue();
            profit += r.profit();
        }
        return new ReportViews.VehiclesReport(from.toString(), to.toString(), rows, revenue, profit,
                org.getCurrency());
    }

    /** Per vehicle over the months [from, to]: [revenue, operating costs, repairs, salaries, financial charges,
     *  principal, -] (also the Premium vehicle economics, ADR SaaS-013). */
    public Map<Long, long[]> vehicleFigures(OrganizationEntity org, YearMonth from, YearMonth to) {
        return vehicleFigures(org, from, to, ways(org));
    }

    private Map<Long, long[]> vehicleFigures(OrganizationEntity org, YearMonth from, YearMonth to,
                                             Map<Long, TransactionDirection> ways) {
        Map<Long, long[]> byVehicle = new HashMap<>();
        for (Object[] row : transactions.vehicleTotals(org.getId(), from.atDay(1), to.atEndOfMonth())) {
            long vehicle = n(row[0]);
            TransactionTotal t = new TransactionTotal(row[1] == null ? null : n(row[1]),
                    TransactionNature.valueOf((String) row[2]), TransactionDirection.valueOf((String) row[3]), vehicle,
                    n(row[5]));
            boolean repair = n(row[4]) == 1;
            long[] f = byVehicle.computeIfAbsent(vehicle, _ -> new long[7]);
            boolean inflow = t.categoryDirection(ways) == TransactionDirection.INFLOW;
            long amount = t.categoryAmount(ways);
            switch (t.nature()) {
                case OPERATING -> {
                    if (inflow) {
                        f[0] += amount;
                    } else if (repair) {
                        f[2] += amount;
                    } else {
                        f[1] += amount;
                    }
                }
                case FINANCIAL_CHARGE -> f[4] += inflow ? -amount : amount;
                case FINANCING -> {
                    if (!inflow) {
                        f[5] += amount;
                    }
                }
                default -> { }
            }
        }
        Map<Long, Long> cost = new LinkedHashMap<>();
        for (Object[] row : payslips.driverCost(org.getId(), from.atDay(1), to.atDay(1))) {
            cost.put(n(row[0]), n(row[1]));
        }
        Map<Long, Map<Long, Long>> collected = new HashMap<>();
        for (Object[] row : collections.byDriverAndVehicle(org.getId(), from.atDay(1), to.atEndOfMonth())) {
            collected.computeIfAbsent(n(row[0]), _ -> new LinkedHashMap<>()).put(n(row[1]), n(row[2]));
        }
        VehicleProfitability.salaryShares(cost, collected)
                .forEach((vehicle, share) -> byVehicle.computeIfAbsent(vehicle, _ -> new long[7])[3] += share);
        return byVehicle;
    }

    public static long profit(long[] f) {
        return f[0] - f[1] - f[2] - f[3] - f[4];
    }

    // ------------------------------------------------------------------ drivers

    /** Drivers over [from, to] (dates; the period may end in the future: projection). */
    public ReportViews.DriversReport drivers(String fromText, String toText) {
        require(FmsFeatures.DRIVER_COMPARISON);
        OrganizationEntity org = organisations.current();
        LocalDate from = date("from", fromText);
        LocalDate to = date("to", toText);
        if (to.isBefore(from)) {
            throw ValidationException.of(FieldError.of("to", "report.period.order"));
        }
        if (ChronoUnit.DAYS.between(from, to) >= MAX_DAYS) {
            throw ValidationException.of(FieldError.of("to", "report.period.tooLong", MAX_DAYS));
        }
        LocalDate today = organisations.today(org);
        CollectionCalendar.Month month = calendar.month(org, from, to);
        List<DriverComparison.Row> rows = DriverComparison.compare(month.rows(), today);
        long expected = 0;
        long received = 0;
        long projectedExpected = 0;
        long projectedReceived = 0;
        for (DriverComparison.Row r : rows) {
            expected += r.expected();
            received += r.received();
            projectedExpected += r.projectedExpected();
            projectedReceived += r.projectedReceived();
        }
        return new ReportViews.DriversReport(from, to, today, to.isAfter(today), rows, expected, received,
                projectedExpected, projectedReceived, org.getCurrency());
    }

    // ------------------------------------------------------------------ comparisons

    /** A month against the same month last year, and the year to date against the previous year's. */
    public ReportViews.ComparisonReport comparison(String monthText) {
        require(FmsFeatures.PERIOD_COMPARISON);
        OrganizationEntity org = organisations.current();
        YearMonth month = monthText == null || monthText.isBlank() ? YearMonth.from(organisations.today(org))
                : month("month", monthText);
        YearMonth previous = month.minusYears(1);
        YearMonth first = YearMonth.of(previous.getYear(), 1);
        Map<Long, TransactionDirection> ways = ways(org);
        Map<Long, String> names = new HashMap<>();
        categories.findByOrganisationIdOrderByDirectionAscSystemDescNameAsc(org.getId())
                .forEach(c -> names.put(c.getId(), c.getName()));
        Map<YearMonth, List<TransactionTotal>> totals = new HashMap<>();
        for (Object[] row : transactions.monthlyTotals(org.getId(), first.atDay(1), month.atEndOfMonth())) {
            YearMonth m = YearMonth.from(LocalDate.ofEpochDay(n(row[0])));
            totals.computeIfAbsent(m, _ -> new ArrayList<>()).add(new TransactionTotal(row[1] == null ? null : n(row[1]),
                    TransactionNature.valueOf((String) row[2]), TransactionDirection.valueOf((String) row[3]),
                    row[4] == null ? null : n(row[4]), n(row[5])));
        }
        Map<YearMonth, long[]> payroll = new HashMap<>();
        for (Object[] row : payslips.costByMonth(org.getId(), first.atDay(1), month.atDay(1))) {
            payroll.put(YearMonth.from(LocalDate.ofEpochDay(n(row[0]))), new long[] {n(row[1]), n(row[2])});
        }
        Map<YearMonth, Long> received = new HashMap<>();
        for (Object[] row : collections.receivedByMonth(org.getId(), first.atDay(1), month.atEndOfMonth())) {
            received.put(YearMonth.from(LocalDate.ofEpochDay(n(row[0]))), n(row[1]));
        }
        List<ReportViews.MonthFigures> series = new ArrayList<>();
        for (YearMonth m = first; !m.isAfter(month); m = m.plusMonths(1)) {
            series.add(figures(m, totals, payroll, received, ways));
        }
        ReportViews.MonthFigures thisMonth = find(series, month);
        ReportViews.MonthFigures lastYear = find(series, previous);
        ReportViews.MonthFigures ytd = sum(series, YearMonth.of(month.getYear(), 1), month, "ytd");
        ReportViews.MonthFigures previousYtd = sum(series, YearMonth.of(previous.getYear(), 1), previous, "ytd-1");
        List<ReportViews.CategoryCompare> byCategory = new ArrayList<>();
        Map<String, long[]> lines = new LinkedHashMap<>();
        for (int i = 0; i < 2; i++) {
            YearMonth m = i == 0 ? month : previous;
            for (TransactionTotal t : totals.getOrDefault(m, List.of())) {
                if (t.nature() != TransactionNature.OPERATING || t.categoryId() == null) {
                    continue;
                }
                String key = t.categoryDirection(ways) + "|" + t.categoryId();
                lines.computeIfAbsent(key, _ -> new long[2])[i] += t.categoryAmount(ways);
            }
        }
        lines.forEach((key, v) -> {
            String[] parts = key.split("\\|");
            long id = Long.parseLong(parts[1]);
            if (v[0] != 0 || v[1] != 0) {
                byCategory.add(new ReportViews.CategoryCompare(id, names.getOrDefault(id, "#" + id),
                        TransactionDirection.valueOf(parts[0]), v[0], v[1], ReportViews.Changes.change(v[0], v[1])));
            }
        });
        byCategory.sort((a, b) -> Long.compare(Math.max(b.current(), b.previous()), Math.max(a.current(), a.previous())));
        return new ReportViews.ComparisonReport(month.toString(), previous.toString(), thisMonth, lastYear,
                ReportViews.Changes.of(thisMonth, lastYear), ytd, previousYtd, ReportViews.Changes.of(ytd, previousYtd),
                series, byCategory, org.getCurrency());
    }

    private static ReportViews.MonthFigures figures(YearMonth m, Map<YearMonth, List<TransactionTotal>> totals,
                                                    Map<YearMonth, long[]> payroll, Map<YearMonth, Long> received,
                                                    Map<Long, TransactionDirection> ways) {
        List<TransactionTotal> t = totals.getOrDefault(m, List.of());
        long[] cost = payroll.getOrDefault(m, new long[2]);
        OperatingResult r = OperatingResult.ofTotals(t, ways, cost[0], cost[1]);
        long in = 0;
        long out = 0;
        for (TransactionTotal x : t) {
            if (x.nature() == TransactionNature.TRANSFER) {
                continue;
            }
            if (x.categoryDirection(ways) == TransactionDirection.INFLOW) {
                in += x.categoryAmount(ways);
            } else {
                out += x.categoryAmount(ways);
            }
        }
        return new ReportViews.MonthFigures(m.toString(), r.totalRevenue(), r.charges(), r.result(),
                received.getOrDefault(m, 0L), in, out);
    }

    private static ReportViews.MonthFigures find(List<ReportViews.MonthFigures> series, YearMonth m) {
        return series.stream().filter(f -> f.month().equals(m.toString())).findFirst()
                .orElse(new ReportViews.MonthFigures(m.toString(), 0, 0, 0, 0, 0, 0));
    }

    private static ReportViews.MonthFigures sum(List<ReportViews.MonthFigures> series, YearMonth from, YearMonth to,
                                                String label) {
        long[] s = new long[6];
        for (ReportViews.MonthFigures f : series) {
            YearMonth m = YearMonth.parse(f.month());
            if (!m.isBefore(from) && !m.isAfter(to)) {
                s[0] += f.revenue();
                s[1] += f.charges();
                s[2] += f.result();
                s[3] += f.collections();
                s[4] += f.cashIn();
                s[5] += f.cashOut();
            }
        }
        return new ReportViews.MonthFigures(label, s[0], s[1], s[2], s[3], s[4], s[5]);
    }

    // ------------------------------------------------------------------ cash forecast

    /** Will there be enough money next month? From today's consolidated cash to the end of next month. */
    public ReportViews.ForecastReport forecast() {
        require(FmsFeatures.CASH_FORECAST);
        OrganizationEntity org = organisations.current();
        LocalDate today = organisations.today(org);
        ProjectionInputs in = projectionInputs(org, today, 2);
        MonthInput rest = in.months().get(0);
        MonthInput next = in.months().get(1);
        CashForecast.Result r = CashForecast.forecast(in.consolidated(),
                new CashForecast.Period(rest.month().toString(), rest.planned(), in.rateBp(), rest.salaries(),
                        rest.loans(), rest.expenses()),
                new CashForecast.Period(next.month().toString(), next.planned(), in.rateBp(), next.salaries(),
                        next.loans(), next.expenses()));
        Long reserved = null;
        if (funds.enabled()) {
            reserved = funds.balances(org).values().stream().mapToLong(Long::longValue).sum();
        }
        return new ReportViews.ForecastReport(today, in.rateBp(), in.monthlyExpenses(), r, reserved, org.getCurrency());
    }

    /**
     * What each month from the current one is expected to bring and cost (the cash forecast's figures; the Premium
     * projection runs them over more months and through scenarios, ADR SaaS-013).
     *
     * @param planned  collections planned by the calendar, open days only (not weighted by the recovery rate)
     * @param salaries current month: validated and unpaid, plus last month's net if this month is not validated yet;
     *                 later months: the latest monthly payroll
     * @param loans    instalments of active loans still due: overdue ones in the current month
     * @param expenses usual operating outflows (average of the last 3 full months), the current month prorated
     */
    public record MonthInput(YearMonth month, long planned, long salaries, long loans, long expenses) {
    }

    /**
     * @param consolidated    today's consolidated cash
     * @param rateBp          recovery rate of the last 90 validated days (10 000 without history)
     * @param monthlyExpenses usual operating outflows of a full month
     */
    public record ProjectionInputs(long consolidated, long rateBp, long monthlyExpenses, List<MonthInput> months) {
    }

    /** The inputs of {@code count} months from today's (1 ≤ count ≤ 12: the calendar reads at most a year). */
    public ProjectionInputs projectionInputs(OrganizationEntity org, LocalDate today, int count) {
        if (count < 1 || count > 12) {
            throw new IllegalArgumentException("count");
        }
        YearMonth current = YearMonth.from(today);
        YearMonth last = current.plusMonths(count - 1L);

        long consolidated = 0;
        Map<Long, Long> balances = ledger.balances(org);
        for (FinancialAccountEntity a : accounts.findByOrganisationIdOrderByIdAsc(org.getId())) {
            if (a.isActive() && a.isIncludedInConsolidated()) {
                consolidated += balances.getOrDefault(a.getId(), a.getOpeningBalance());
            }
        }

        // recovery rate of the last 90 validated days (100 % without history)
        Object[] sums = first(points.sums(org.getId(), today.minusDays(RATE_DAYS), today.minusDays(1)));
        long pointExpected = n(sums[0]);
        long pointReceived = n(sums[1]);
        long rateBp = pointExpected <= 0 ? 10_000 : java.math.BigDecimal.valueOf(pointReceived)
                .multiply(java.math.BigDecimal.valueOf(10_000))
                .divide(java.math.BigDecimal.valueOf(pointExpected), 0, java.math.RoundingMode.HALF_UP).longValueExact();

        // planned collections: today (not validated yet) to the end of the last month
        long[] planned = new long[count];
        for (CollectionCalendar.DriverRow row : calendar.month(org, today, last.atEndOfMonth()).rows()) {
            for (CollectionCalendar.Cell c : row.cells()) {
                boolean open = c.date().isAfter(today) || c.state() == CalendarState.PENDING
                        || c.state() == CalendarState.NONE;
                if (!open) {
                    continue;
                }
                long due = Math.max(0, c.expected() - (c.date().equals(today) ? c.received() : 0));
                int i = (int) current.until(YearMonth.from(c.date()), ChronoUnit.MONTHS);
                if (i >= 0 && i < count) {
                    planned[i] += due;
                }
            }
        }

        // salaries: validated and not paid, then this month's if not validated yet, then the latest payroll
        long validatedUnpaid = payslips.findByOrganisationIdAndStatus(org.getId(), PayslipStatus.VALIDATED).stream()
                .mapToLong(PayslipEntity::getNetPayable).sum();
        long lastMonthNet = nz(payslips.netOfMonth(org.getId(), current.minusMonths(1).atDay(1)));
        boolean currentValidated = payslips.findByOrganisationIdAndPeriodOrderByIdAsc(org.getId(), current.atDay(1))
                .stream().anyMatch(p -> p.getStatus() == PayslipStatus.VALIDATED || p.getStatus() == PayslipStatus.PAID);
        long salariesRest = validatedUnpaid + (currentValidated ? 0 : lastMonthNet);
        long salariesLater = currentValidated ? nz(payslips.netOfMonth(org.getId(), current.atDay(1))) : lastMonthNet;

        // instalments of active loans: overdue and due this month, then month by month
        Map<Long, Boolean> active = new HashMap<>();
        for (LoanEntity l : loans.findByOrganisationIdOrderByIdDesc(org.getId())) {
            active.put(l.getId(), l.getStatus() == LoanStatus.ACTIVE);
        }
        long[] loanDue = new long[count];
        for (LoanInstalmentEntity i : instalments.findByOrganisationIdOrderByLoanIdAscSeqAsc(org.getId())) {
            if (!active.getOrDefault(i.getLoanId(), false) || i.getStatus() != InstalmentStatus.DUE) {
                continue;
            }
            int k = (int) Math.max(0, current.until(YearMonth.from(i.getDueDate()), ChronoUnit.MONTHS));
            if (k < count) {
                loanDue[k] += i.getTotal();
            }
        }

        // usual expenses: operating outflows, average of the last 3 full months; the rest of this month prorated
        Map<Long, TransactionDirection> ways = ways(org);
        long expenses = 0;
        YearMonth firstMonth = current.minusMonths(EXPENSE_MONTHS);
        for (Object[] row : transactions.monthlyTotals(org.getId(), firstMonth.atDay(1),
                current.minusMonths(1).atEndOfMonth())) {
            TransactionTotal t = new TransactionTotal(row[1] == null ? null : n(row[1]),
                    TransactionNature.valueOf((String) row[2]), TransactionDirection.valueOf((String) row[3]), null,
                    n(row[5]));
            if (t.nature() == TransactionNature.OPERATING && t.categoryDirection(ways) == TransactionDirection.OUTFLOW) {
                expenses += t.categoryAmount(ways);
            }
        }
        long monthly = expenses / EXPENSE_MONTHS;
        int daysLeft = current.lengthOfMonth() - today.getDayOfMonth() + 1;
        long expensesRest = java.math.BigDecimal.valueOf(monthly).multiply(java.math.BigDecimal.valueOf(daysLeft))
                .divide(java.math.BigDecimal.valueOf(current.lengthOfMonth()), 0, java.math.RoundingMode.HALF_UP)
                .longValueExact();

        List<MonthInput> months = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            months.add(new MonthInput(current.plusMonths(i), planned[i], i == 0 ? salariesRest : salariesLater,
                    loanDue[i], i == 0 ? expensesRest : monthly));
        }
        return new ProjectionInputs(consolidated, rateBp, monthly, List.copyOf(months));
    }

    // ------------------------------------------------------------------ loans

    /** Statement of a loan: paid, remaining, its fund and how far it covers the next instalment. */
    public ReportViews.LoanStatement loan(long loanId) {
        require(FmsFeatures.ADVANCED_LOANS);
        OrganizationEntity org = organisations.current();
        LoanView loan = loanService.get(loanId);
        long paidPrincipal = 0;
        long paidInterest = 0;
        long paidInsurance = 0;
        long remainingInterest = 0;
        long remainingInsurance = 0;
        LocalDate lastDue = null;
        for (InstalmentView i : loan.instalments()) {
            boolean done = i.status() != InstalmentStatus.DUE;
            if (done) {
                paidPrincipal += i.principal();
                paidInterest += i.interest();
                paidInsurance += i.insurance();
            } else {
                remainingInterest += i.interest();
                remainingInsurance += i.insurance();
            }
            if (lastDue == null || i.dueDate().isAfter(lastDue)) {
                lastDue = i.dueDate();
            }
        }
        Long fundBalance = funds.enabled() ? funds.loanFundBalance(org, loanId) : null;
        Long next = loan.nextDue() == null ? null : loan.nextDue().total();
        Long coverBp = fundBalance == null || next == null || next == 0 ? null
                : java.math.BigDecimal.valueOf(Math.max(0, fundBalance)).multiply(java.math.BigDecimal.valueOf(10_000))
                .divide(java.math.BigDecimal.valueOf(next), 0, java.math.RoundingMode.DOWN).longValueExact();
        return new ReportViews.LoanStatement(loanId, loan.label(), loan.principal(), paidPrincipal, paidInterest,
                paidInsurance, loan.outstanding(), remainingInterest, remainingInsurance, loan.dueCount(), lastDue,
                loan.nextDue() == null ? null : loan.nextDue().dueDate(), next, fundBalance, coverBp,
                org.getCurrency());
    }

    // ------------------------------------------------------------------ helpers

    private void require(String feature) {
        if (!access.roleCanEdit(ModuleArea.FUNDS)) {
            throw new AccessDeniedException("Reports are read by the owner and the accountant");
        }
        access.requireFeature(feature);
    }

    private Map<Long, TransactionDirection> ways(OrganizationEntity org) {
        Map<Long, TransactionDirection> ways = new HashMap<>();
        for (TransactionCategoryEntity c : categories.findByOrganisationIdOrderByDirectionAscSystemDescNameAsc(org.getId())) {
            ways.put(c.getId(), c.getDirection());
        }
        return ways;
    }

    /** A month yyyy-MM of a request (422 {@code validation.month}). */
    public static YearMonth month(String field, String text) {
        if (text == null || text.isBlank()) {
            throw ValidationException.of(FieldError.of(field, "validation.required"));
        }
        try {
            return YearMonth.parse(text.trim());
        } catch (DateTimeParseException e) {
            throw ValidationException.of(FieldError.of(field, "validation.month"));
        }
    }

    static LocalDate date(String field, String text) {
        return Inputs.date(field, text);
    }

    private static Object[] first(List<Object[]> rows) {
        return rows.isEmpty() ? new Object[] {0L, 0L} : rows.getFirst();
    }

    private static long n(Object value) {
        return value == null ? 0 : ((Number) value).longValue();
    }

    private static long nz(Long value) {
        return value == null ? 0 : value;
    }
}
