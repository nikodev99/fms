package org.gu.fms.server.collection;

import org.gu.fms.domain.collection.*;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.driver.DriverAssignment;
import org.gu.fms.domain.finance.OperationsSettings;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.domain.vehicle.Vehicle;
import org.gu.fms.server.collection.api.DailyPointView;
import org.gu.fms.server.collection.api.PointRowView;
import org.gu.fms.server.collection.api.ValidatePointRequest;
import org.gu.fms.server.driver.DriverAssignmentRepository;
import org.gu.fms.server.finance.Ledger;
import org.gu.fms.server.finance.TreasuryNames;
import org.gu.fms.server.fund.FundService;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationRepository;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.crud.DisplayFormats;
import org.gu.fms.server.settings.CollectionPolicyService;
import org.gu.fms.server.settings.ModuleArea;
import org.gu.fms.server.settings.OperationsSettingsService;
import org.gu.fms.server.settings.SettingsAccess;
import org.gu.fms.server.tenant.NoTenantException;
import org.gu.fms.server.vehicle.VehicleEntity;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Daily point (desktop DailyPointService): for each driver concerned that day, expected and received are frozen and
 * the difference goes to his account (shortage = debt, surplus = credit). Validation only handles the drivers not
 * pointed yet: a driver who pays afterwards can be pointed later without touching the others; a collection or credit
 * note dated a pointed day gives a regularisation on his account (collections service).
 */
@Service
@Transactional(readOnly = true)
public class DailyPointService {

    static final String AUDIT_TYPE = "daily_point";

    private final DailyPointRepository points;
    private final CollectionEntryRepository collections;
    private final DriverAssignmentRepository assignments;
    private final VehicleRepository vehicles;
    private final DriverLedgerService driverLedger;
    private final Ledger ledger;
    private final TreasuryNames names;
    private final CollectionPolicyService policies;
    private final OperationsSettingsService operations;
    private final OrganizationService organisations;
    private final OrganizationRepository organisationRepository;
    private final SettingsAccess access;
    private final AuditLog audit;
    private final Clock clock;

    /** The collections of a validated batch are shared out in the funds (ADR SaaS-009); resolved at use. */
    private final org.springframework.beans.factory.ObjectProvider<FundService> funds;

    public DailyPointService(DailyPointRepository points, CollectionEntryRepository collections,
                             DriverAssignmentRepository assignments, VehicleRepository vehicles,
                             DriverLedgerService driverLedger, Ledger ledger, TreasuryNames names,
                             CollectionPolicyService policies, OperationsSettingsService operations,
                             OrganizationService organisations, OrganizationRepository organisationRepository,
                             SettingsAccess access, AuditLog audit, Clock clock,
                             org.springframework.beans.factory.ObjectProvider<FundService> funds) {
        this.funds = funds;
        this.points = points;
        this.collections = collections;
        this.assignments = assignments;
        this.vehicles = vehicles;
        this.driverLedger = driverLedger;
        this.ledger = ledger;
        this.names = names;
        this.policies = policies;
        this.operations = operations;
        this.organisations = organisations;
        this.organisationRepository = organisationRepository;
        this.access = access;
        this.audit = audit;
        this.clock = clock;
    }

    public DailyPointView day(LocalDate date) {
        OrganizationEntity org = organisations.current();
        LocalDate today = organisations.today(org);
        DailyPointPlanner.Day d = days(org, date, date, today).get(date);
        TreasuryNames.Names n = names.load(org.getId());
        List<PointRowView> rows = new ArrayList<>();
        long expected = 0;
        long received = 0;
        int pending = 0;
        for (DailyPointPlanner.Row r : DailyPointPlanner.rows(d)) {
            PointRowView v = view(r, n);
            rows.add(v);
            expected += v.expected();
            received += v.received();
            if (!r.validated()) {
                pending++;
            }
        }
        rows.sort((a, b) -> String.CASE_INSENSITIVE_ORDER.compare(a.driverName(), b.driverName()));
        return new DailyPointView(date, d.covered(), d.restDay(), rows, pending, expected, received,
                received - expected, access.roleCanEdit(ModuleArea.CASH) && !date.isAfter(today), org.getCurrency());
    }

    /** Drivers not pointed yet, per day of [from, to] (days without anyone pending are absent). */
    public Map<LocalDate, Integer> pendingByDay(OrganizationEntity org, LocalDate from, LocalDate to) {
        Map<LocalDate, Integer> result = new LinkedHashMap<>();
        if (to.isBefore(from)) {
            return result;
        }
        days(org, from, to, organisations.today(org)).forEach((day, d) -> {
            int n = DailyPointPlanner.pending(d);
            if (n > 0) {
                result.put(day, n);
            }
        });
        return result;
    }

    /** Validates the drivers of the day not pointed yet; returns the day refreshed. */
    @Transactional
    public DailyPointView validate(ValidatePointRequest request) {
        access.requireEdit(ModuleArea.CASH);
        // one validation at a time per organisation (two cashiers clicking together)
        OrganizationEntity org = organisationRepository.lockById(organisations.current().getId())
                .orElseThrow(NoTenantException::new);
        LocalDate day = request.date();
        if (day == null) {
            throw ValidationException.of(FieldError.of("date", "validation.required"));
        }
        LocalDate today = organisations.today(org);
        if (day.isAfter(today)) {
            throw ValidationException.of(FieldError.of("date", "dailyPoint.future"));
        }
        List<FieldError> dateErrors = new ArrayList<>();
        ledger.checkStart(day, dateErrors);
        ValidationException.throwIfAny(dateErrors);
        Map<Long, ValidatePointRequest.Decision> decisions = new HashMap<>();
        if (request.decisions() != null) {
            for (ValidatePointRequest.Decision decision : request.decisions()) {
                if (decision != null && decision.driverId() != null) {
                    decisions.put(decision.driverId(), decision);
                }
            }
        }
        TreasuryNames.Names n = names.load(org.getId());
        List<FieldError> errors = new ArrayList<>();
        List<DailyPointPlanner.Row> todo = new ArrayList<>();
        for (DailyPointPlanner.Row r : DailyPointPlanner.rows(days(org, day, day, today).get(day))) {
            if (r.validated()) {
                continue;
            }
            ValidatePointRequest.Decision decision = decisions.get(r.driverId());
            DaySituation situation = decision == null || decision.situation() == null ? DaySituation.NORMAL
                    : decision.situation();
            if (!DailyPointRules.validate(situation, decision == null ? null : decision.reason()).isEmpty()) {
                errors.add(FieldError.of(null, "dailyPoint.exemptReasonFor", n.driver(r.driverId())));
            }
            todo.add(r);
        }
        ValidationException.throwIfAny(errors);
        if (todo.isEmpty()) {
            throw ValidationException.of(FieldError.of(null, "dailyPoint.nothingToValidate"));
        }
        CurrencyUnit currency = org.currencyUnit();
        Instant now = clock.instant();
        String user = ledger.user();
        List<FundService.Validated> batch = new ArrayList<>();
        for (DailyPointPlanner.Row r : todo) {
            batch.add(new FundService.Validated(r.driverId(), r.received()));
            ValidatePointRequest.Decision decision = decisions.get(r.driverId());
            DaySituation situation = decision == null || decision.situation() == null ? DaySituation.NORMAL
                    : decision.situation();
            DailyPoint point = DailyPointRules.compute(day, r.driverId(), r.vehicleId(),
                    Money.of(r.plannedExpected(), currency), Money.of(r.received(), currency), situation,
                    decision == null ? null : decision.reason(), user, now);
            DailyPointEntity saved = points.saveAndFlush(new DailyPointEntity(org.getId(), point, now));
            audit.created(AUDIT_TYPE, saved.getId(), snapshot(saved));
            driverLedger.post(org, r.driverId(), day, LedgerRubric.SHORTAGE,
                    DailyPointRules.shortageMovement(saved.toDomain(currency)), LedgerSource.DAILY_POINT,
                    saved.getId(), "Point du " + DisplayFormats.date(day));
        }
        FundService fundService = funds.getIfAvailable();
        if (fundService != null) {
            fundService.allocateDay(org, day, batch);
        }
        return day(day);
    }

    /** The day [from, to] hold for the planner (one query per table for the whole range). */
    Map<LocalDate, DailyPointPlanner.Day> days(OrganizationEntity org, LocalDate from, LocalDate to, LocalDate today) {
        CurrencyUnit currency = org.currencyUnit();
        OperationsSettings ops = operations.current();
        CollectionPolicy policy = policies.current();
        Map<Long, Vehicle> vehicleById = vehicles.findByOrganisationIdOrderByRegistrationAsc(org.getId()).stream()
                .collect(Collectors.toMap(VehicleEntity::getId, v -> v.toDomain(currency)));
        List<DriverAssignment> overlapping = assignments.findByOrganisationIdOrderByStartDateDesc(org.getId()).stream()
                .filter(a -> !a.getStartDate().isAfter(to) && (a.getEndDate() == null || !a.getEndDate().isBefore(from)))
                .map(a -> a.toDomain(currency))
                .toList();
        Map<LocalDate, Map<Long, Long>> received = new HashMap<>();
        Map<LocalDate, Map<Long, Long>> firstVehicle = new HashMap<>();
        List<CollectionEntryEntity> entries = new ArrayList<>(
                collections.findByOrganisationIdAndDateBetweenOrderByDateDescIdDesc(org.getId(), from, to));
        entries.sort(Comparator.comparingLong(CollectionEntryEntity::getId));
        for (CollectionEntryEntity c : entries) {
            received.computeIfAbsent(c.getDate(), k -> new LinkedHashMap<>()).merge(c.getDriverId(), c.signed(), Long::sum);
            firstVehicle.computeIfAbsent(c.getDate(), k -> new LinkedHashMap<>()).putIfAbsent(c.getDriverId(), c.getVehicleId());
        }
        Map<LocalDate, Map<Long, DailyPoint>> done = new HashMap<>();
        for (DailyPointEntity p : points.findByOrganisationIdAndDateBetween(org.getId(), from, to)) {
            done.computeIfAbsent(p.getDate(), k -> new LinkedHashMap<>()).put(p.getDriverId(), p.toDomain(currency));
        }
        Map<LocalDate, DailyPointPlanner.Day> result = new LinkedHashMap<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            LocalDate day = d;
            List<DriverAssignment> active = overlapping.stream().filter(a -> a.isActiveOn(day)).toList();
            result.put(day, new DailyPointPlanner.Day(day, ops.covers(day), policy.isRestDay(day), day.equals(today),
                    active, vehicleById, received.getOrDefault(day, Map.of()), firstVehicle.getOrDefault(day, Map.of()),
                    done.getOrDefault(day, Map.of())));
        }
        return result;
    }

    /** "driverId:date" of the points validated in [from, to]. */
    public java.util.Set<String> pointedKeys(OrganizationEntity org, LocalDate from, LocalDate to) {
        return points.findByOrganisationIdAndDateBetween(org.getId(), from, to).stream()
                .map(p -> p.getDriverId() + ":" + p.getDate()).collect(Collectors.toSet());
    }

    public boolean isPointed(OrganizationEntity org, long driverId, LocalDate day) {
        return points.existsByOrganisationIdAndDriverIdAndDate(org.getId(), driverId, day);
    }

    private static PointRowView view(DailyPointPlanner.Row r, TreasuryNames.Names n) {
        DailyPoint p = r.point();
        long expected = p != null ? p.expected().minor() : r.plannedExpected();
        long received = p != null ? p.received().minor() : r.received();
        return new PointRowView(r.date(), r.driverId(), n.driver(r.driverId()), r.vehicleId(), n.vehicle(r.vehicleId()),
                r.plannedExpected(), received, r.vehicleUnavailable(), p != null, expected,
                p != null ? p.difference().minor() : received - expected,
                p != null ? p.situation() : DaySituation.NORMAL, p == null ? null : p.reason(),
                p == null ? null : p.validatedBy(), p == null ? null : p.validatedAt());
    }

    private static Map<String, Object> snapshot(DailyPointEntity p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("date", p.getDate().toString());
        m.put("driverId", p.getDriverId());
        m.put("vehicleId", p.getVehicleId());
        m.put("expected", p.getExpected());
        m.put("received", p.getReceived());
        m.put("difference", p.getDifference());
        m.put("situation", p.getSituation().name());
        m.put("reason", p.getReason());
        return m;
    }
}
