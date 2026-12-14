package org.gu.fms.server.planning;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.Percent;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.driver.DriverAssignment;
import org.gu.fms.domain.driver.PayScheme;
import org.gu.fms.domain.finance.OperationsSettings;
import org.gu.fms.domain.planning.*;
import org.gu.fms.domain.report.CashForecast;
import org.gu.fms.domain.vehicle.VehicleStatus;
import org.gu.fms.server.collection.CollectionEntryRepository;
import org.gu.fms.server.driver.DriverAssignmentEntity;
import org.gu.fms.server.driver.DriverAssignmentRepository;
import org.gu.fms.server.driver.DriverEntity;
import org.gu.fms.server.driver.DriverRepository;
import org.gu.fms.server.fund.FundService;
import org.gu.fms.server.main.RepairService;
import org.gu.fms.server.main.api.RepairView;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.planning.api.PlanningViews;
import org.gu.fms.server.report.ReportService;
import org.gu.fms.server.settings.*;
import org.gu.fms.server.subscription.FmsFeatures;
import org.gu.fms.server.vehicle.VehicleEntity;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Premium planning (ADR SaaS-013): cash projection in three scenarios, vehicle economics (break-even, ROI, payback),
 * fleet expansion and financing offers. Figures computed here; the domain does the arithmetic.
 */
@Service
@Transactional(readOnly = true)
public class PlanningService {

    static final Set<Integer> HORIZONS = Set.of(3, 6, 12);
    static final int WINDOW_MONTHS = 3;
    static final int MAX_VEHICLES = 10;
    static final int MAX_OFFERS = 4;

    private final ReportService reports;
    private final PlanningAssumptionsService assumptions;
    private final CollectionEntryRepository collections;
    private final VehicleRepository vehicles;
    private final DriverAssignmentRepository assignments;
    private final DriverRepository drivers;
    private final RepairService repairs;
    private final OperationsSettingsService operations;
    private final FundService funds;
    private final OrganizationService organisations;
    private final SettingsAccess access;

    public PlanningService(ReportService reports, PlanningAssumptionsService assumptions,
                           CollectionEntryRepository collections, VehicleRepository vehicles,
                           DriverAssignmentRepository assignments, DriverRepository drivers, RepairService repairs,
                           OperationsSettingsService operations, FundService funds, OrganizationService organisations,
                           SettingsAccess access) {
        this.reports = reports;
        this.assumptions = assumptions;
        this.collections = collections;
        this.vehicles = vehicles;
        this.assignments = assignments;
        this.drivers = drivers;
        this.repairs = repairs;
        this.operations = operations;
        this.funds = funds;
        this.organisations = organisations;
        this.access = access;
    }

    // ------------------------------------------------------------------ forecast

    public PlanningViews.ForecastView forecast(int horizon) {
        require(FmsFeatures.ADVANCED_FORECASTING);
        if (!HORIZONS.contains(horizon)) {
            throw ValidationException.of(FieldError.of("horizon", "planning.horizon"));
        }
        OrganizationEntity org = organisations.current();
        LocalDate today = organisations.today(org);
        ReportService.ProjectionInputs in = reports.projectionInputs(org, today, horizon);
        List<CashProjection.Month> months = months(in);
        Map<Scenario, Scenario.Assumptions> a = assumptions.current();
        List<CashProjection.Result> scenarios = new ArrayList<>();
        List<PlanningViews.AssumptionView> used = new ArrayList<>();
        for (Scenario s : Scenario.values()) {
            scenarios.add(CashProjection.project(in.consolidated(), months, a.get(s)));
            used.add(new PlanningViews.AssumptionView(s, a.get(s).collectionsBp(), a.get(s).costsBp()));
        }
        List<PlanningViews.MonthInputView> inputs = new ArrayList<>();
        for (int i = 0; i < months.size(); i++) {
            CashProjection.Month m = months.get(i);
            inputs.add(new PlanningViews.MonthInputView(m.month(), in.months().get(i).planned(), m.collections(),
                    m.salaries(), m.operating(), m.loans()));
        }
        Long reserved = funds.enabled()
                ? funds.balances(org).values().stream().mapToLong(Long::longValue).sum() : null;
        return new PlanningViews.ForecastView(today, horizon, in.consolidated(), in.rateBp(), in.monthlyExpenses(),
                inputs, used, scenarios, reserved, org.getCurrency());
    }

    private static List<CashProjection.Month> months(ReportService.ProjectionInputs in) {
        List<CashProjection.Month> months = new ArrayList<>();
        for (ReportService.MonthInput m : in.months()) {
            months.add(new CashProjection.Month(m.month().toString(),
                    CashForecast.expectedCollections(m.planned(), in.rateBp()), m.salaries(), m.expenses(), m.loans()));
        }
        return months;
    }

    // ------------------------------------------------------------------ vehicles

    public PlanningViews.VehiclesView vehicles() {
        require(FmsFeatures.VEHICLE_ECONOMICS);
        OrganizationEntity org = organisations.current();
        LocalDate today = organisations.today(org);
        YearMonth current = YearMonth.from(today);
        OperationsSettings ops = operations.current();
        YearMonth start = ops.startDate() == null ? current.minusMonths(WINDOW_MONTHS) : YearMonth.from(ops.startDate());

        // recent window: the last 3 full months since the start; none yet: the current month to date
        YearMonth to = current.minusMonths(1);
        YearMonth from = to.minusMonths(WINDOW_MONTHS - 1L);
        if (from.isBefore(start)) {
            from = start;
        }
        boolean partial = from.isAfter(to);
        if (partial) {
            from = current;
            to = current;
        }
        LocalDate lastDay = partial ? today : to.atEndOfMonth();
        int months = (int) from.until(to, ChronoUnit.MONTHS) + 1;
        YearMonth since = start.isAfter(to) ? to : start;

        Map<Long, long[]> window = reports.vehicleFigures(org, from, to);
        Map<Long, long[]> lifetime = reports.vehicleFigures(org, since, to);
        Map<Long, Integer> days = new HashMap<>();
        for (Object[] row : collections.activeDaysByVehicle(org.getId(), from.atDay(1), lastDay)) {
            days.put(((Number) row[0]).longValue(), ((Number) row[1]).intValue());
        }
        Map<Long, Integer> commission = commissions(org, today);
        Map<Long, Long> repaired = new HashMap<>();
        for (RepairView r : repairs.list()) {
            repaired.put(r.vehicleId(), r.total());
        }

        List<VehicleEconomics.Row> rows = new ArrayList<>();
        for (VehicleEntity v : vehicles.findByOrganisationIdOrderByRegistrationAsc(org.getId())) {
            long[] w = window.get(v.getId());
            boolean retired = v.getStatus() == VehicleStatus.SOLD || v.getStatus() == VehicleStatus.INACTIVE;
            if (w == null && retired) {
                continue;
            }
            long[] f = w == null ? new long[7] : w;
            long[] l = lifetime.getOrDefault(v.getId(), new long[7]);
            YearMonth owned = since;
            if (v.getAcquisitionDate() != null && YearMonth.from(v.getAcquisitionDate()).isAfter(owned)) {
                owned = YearMonth.from(v.getAcquisitionDate());
            }
            int monthsOwned = (int) Math.max(1, owned.until(to, ChronoUnit.MONTHS) + 1);
            rows.add(VehicleEconomics.of(new VehicleEconomics.Input(v.getId(), v.getRegistration(), months,
                    days.getOrDefault(v.getId(), 0), f[0], f[1], f[2], f[3], f[4], f[5], commission.get(v.getId()),
                    ReportService.profit(l), monthsOwned, v.getPurchasePrice(), repaired.getOrDefault(v.getId(), 0L),
                    v.getRepairThreshold())));
        }
        rows.sort(Comparator.comparingLong(VehicleEconomics.Row::monthlyProfit).reversed());
        return new PlanningViews.VehiclesView(from.toString(), to.toString(), months, partial, since.toString(),
                rows, org.getCurrency());
    }

    /** Commission of each vehicle's primary driver today, when the pay scheme has one. */
    private Map<Long, Integer> commissions(OrganizationEntity org, LocalDate today) {
        Map<Long, DriverEntity> byId = new HashMap<>();
        drivers.findByOrganisationIdOrderByLastNameAscFirstNameAsc(org.getId()).forEach(d -> byId.put(d.getId(), d));
        Map<Long, Integer> result = new HashMap<>();
        for (DriverAssignmentEntity a : assignments.findActiveOn(org.getId(), today)) {
            DriverEntity entity = byId.get(a.getDriverId());
            if (a.getRole() != DriverAssignment.AssignmentRole.PRIMARY || entity == null) {
                continue;
            }
            var d = entity.toDomain(org.currencyUnit());
            if (d.commissionRate() != null
                    && (d.payScheme() == PayScheme.PERCENTAGE || d.payScheme() == PayScheme.FIXED_PLUS_COMMISSION)) {
                result.put(a.getVehicleId(), (int) d.commissionRate().basisPoints());
            }
        }
        return result;
    }

    // ------------------------------------------------------------------ expansion

    public PlanningViews.ExpansionView expansion(PlanningViews.ExpansionRequest request) {
        require(FmsFeatures.FLEET_SIMULATION);
        int horizon = request.horizon() == null ? 36 : request.horizon();
        List<FieldError> errors = new ArrayList<>();
        if (horizon < 12 || horizon > 60) {
            errors.add(FieldError.of("horizon", "planning.expansion.horizon"));
        }
        List<FleetExpansion.Vehicle> list = new ArrayList<>();
        List<PlanningViews.ExpansionVehicle> given = request.vehicles() == null ? List.of() : request.vehicles();
        if (given.isEmpty() || given.size() > MAX_VEHICLES) {
            errors.add(FieldError.of("vehicles", "planning.expansion.vehicles", MAX_VEHICLES));
        }
        for (int i = 0; i < given.size() && i < MAX_VEHICLES; i++) {
            FleetExpansion.Vehicle v = vehicle(given.get(i), "vehicles[" + i + "].", errors);
            if (v != null) {
                list.add(v);
            }
        }
        ValidationException.throwIfAny(errors);

        OrganizationEntity org = organisations.current();
        LocalDate today = organisations.today(org);
        ReportService.ProjectionInputs in = reports.projectionInputs(org, today, 12);
        List<CashProjection.Month> months = months(in);
        Map<Scenario, Scenario.Assumptions> a = assumptions.current();
        YearMonth first = YearMonth.from(today).plusMonths(1);
        List<FleetExpansion.Result> results = new ArrayList<>();
        for (Scenario s : Scenario.values()) {
            CashProjection.Result fleet = CashProjection.project(in.consolidated(), months, a.get(s));
            List<Long> nets = fleet.rows().stream().skip(1).map(CashProjection.Row::net).toList();
            long opening = fleet.rows().getFirst().closing();
            results.add(FleetExpansion.simulate(list, a.get(s), horizon, first, opening, nets));
        }
        return new PlanningViews.ExpansionView(first.toString(), horizon, months.size() - 1, results,
                org.getCurrency());
    }

    private static FleetExpansion.Vehicle vehicle(PlanningViews.ExpansionVehicle v, String p, List<FieldError> errors) {
        int before = errors.size();
        int count = v.count() == null ? 1 : v.count();
        if (count < 1 || count > 50) {
            errors.add(FieldError.of(p + "count", "planning.expansion.count"));
        }
        long price = positive(p + "price", v.price(), errors);
        long down = v.downPayment() == null ? price : v.downPayment();
        if (down < 0 || down > price) {
            errors.add(FieldError.of(p + "downPayment", "planning.expansion.downPayment"));
        }
        long loan = price - down;
        Percent rate = Percent.ZERO;
        int loanMonths = v.loanMonths() == null ? 0 : v.loanMonths();
        long fees = v.fees() == null ? 0 : v.fees();
        long insurance = v.monthlyInsurance() == null ? 0 : v.monthlyInsurance();
        if (loan > 0) {
            rate = percent(p + "annualRate", v.annualRate(), errors);
            if (loanMonths < 1 || loanMonths > 120) {
                errors.add(FieldError.of(p + "loanMonths", "planning.loan.months"));
            }
            if (loan > 0 && (fees < 0 || fees >= loan)) {
                errors.add(FieldError.of(p + "fees", "planning.loan.fees"));
            }
            if (insurance < 0) {
                errors.add(FieldError.of(p + "monthlyInsurance", "validation.notNegative"));
            }
        }
        long daily = zeroOrMore(p + "dailyCollection", v.dailyCollection(), errors);
        int days = v.daysPerMonth() == null ? -1 : v.daysPerMonth();
        if (days < 0 || days > 31) {
            errors.add(FieldError.of(p + "daysPerMonth", "planning.expansion.days"));
        }
        Percent commission = v.commission() == null ? Percent.ZERO : percent(p + "commission", v.commission(), errors);
        long salary = v.fixedSalary() == null ? 0 : zeroOrMore(p + "fixedSalary", v.fixedSalary(), errors);
        long costs = zeroOrMore(p + "monthlyCosts", v.monthlyCosts(), errors);
        if (errors.size() > before) {
            return null;
        }
        String label = v.label() == null || v.label().isBlank() ? "Véhicule" : v.label().strip();
        return new FleetExpansion.Vehicle(label, count, price, down, rate, loanMonths, fees, insurance, daily, days,
                (int) commission.basisPoints(), salary, costs);
    }

    // ------------------------------------------------------------------ financing

    public PlanningViews.FinancingView financing(PlanningViews.FinancingRequest request) {
        require(FmsFeatures.FINANCING_ANALYSIS);
        List<FieldError> errors = new ArrayList<>();
        List<PlanningViews.FinancingOffer> given = request.offers() == null ? List.of() : request.offers();
        if (given.isEmpty() || given.size() > MAX_OFFERS) {
            errors.add(FieldError.of("offers", "planning.financing.offers", MAX_OFFERS));
        }
        List<FinancingAnalysis.Offer> offers = new ArrayList<>();
        for (int i = 0; i < given.size() && i < MAX_OFFERS; i++) {
            PlanningViews.FinancingOffer o = given.get(i);
            String p = "offers[" + i + "].";
            int before = errors.size();
            long amount = positive(p + "amount", o.amount(), errors);
            Percent rate = percent(p + "annualRate", o.annualRate(), errors);
            int months = o.months() == null ? 0 : o.months();
            if (months < 1 || months > 120) {
                errors.add(FieldError.of(p + "months", "planning.loan.months"));
            }
            long fees = o.fees() == null ? 0 : o.fees();
            if (fees < 0 || (amount > 0 && fees >= amount)) {
                errors.add(FieldError.of(p + "fees", "planning.loan.fees"));
            }
            long insurance = o.monthlyInsurance() == null ? 0 : zeroOrMore(p + "monthlyInsurance",
                    o.monthlyInsurance(), errors);
            if (errors.size() == before) {
                String label = o.label() == null || o.label().isBlank() ? "Offre " + (i + 1) : o.label().strip();
                offers.add(new FinancingAnalysis.Offer(label, amount, rate, months, fees, insurance));
            }
        }
        if (request.contribution() != null && request.contribution() < 0) {
            errors.add(FieldError.of("contribution", "validation.notNegative"));
        }
        ValidationException.throwIfAny(errors);
        List<FinancingAnalysis.Result> results = FinancingAnalysis.compare(offers, request.contribution());
        String cheapest = results.stream().min(Comparator.comparingLong(FinancingAnalysis.Result::costOfCredit))
                .map(FinancingAnalysis.Result::label).orElse(null);
        String lowest = results.stream().min(Comparator.comparing(FinancingAnalysis.Result::effectiveAnnualRate))
                .map(FinancingAnalysis.Result::label).orElse(null);
        return new PlanningViews.FinancingView(results, request.contribution(), cheapest, lowest,
                organisations.current().getCurrency());
    }

    // ------------------------------------------------------------------ helpers

    private void require(String feature) {
        if (!access.roleCanEdit(ModuleArea.FUNDS)) {
            throw new AccessDeniedException("Planning is read by the owner and the accountant");
        }
        access.requireFeature(feature);
    }

    private static long positive(String field, Long value, List<FieldError> errors) {
        if (value == null || value <= 0) {
            errors.add(FieldError.of(field, value == null ? "validation.required" : "validation.positive"));
            return 0;
        }
        return value;
    }

    private static long zeroOrMore(String field, Long value, List<FieldError> errors) {
        if (value == null || value < 0) {
            errors.add(FieldError.of(field, value == null ? "validation.required" : "validation.notNegative"));
            return 0;
        }
        return value;
    }

    private static Percent percent(String field, BigDecimal value, List<FieldError> errors) {
        if (value == null) {
            errors.add(FieldError.of(field, "validation.required"));
            return Percent.ZERO;
        }
        try {
            return new Percent(value);
        } catch (IllegalArgumentException e) {
            errors.add(FieldError.of(field, "validation.percent"));
            return Percent.ZERO;
        }
    }
}
