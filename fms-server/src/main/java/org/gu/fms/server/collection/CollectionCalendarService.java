package org.gu.fms.server.collection;

import org.gu.fms.domain.collection.CollectionCalendar;
import org.gu.fms.domain.collection.CollectionKind;
import org.gu.fms.domain.collection.CollectionPolicy;
import org.gu.fms.domain.collection.DailyPoint;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.driver.DriverAssignment;
import org.gu.fms.domain.finance.OperationsSettings;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.vehicle.Vehicle;
import org.gu.fms.server.collection.api.CalendarView;
import org.gu.fms.server.driver.DriverAssignmentRepository;
import org.gu.fms.server.driver.DriverEntity;
import org.gu.fms.server.driver.DriverRepository;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.settings.CollectionPolicyService;
import org.gu.fms.server.settings.OperationsSettingsService;
import org.gu.fms.server.vehicle.VehicleEntity;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Collection calendar and recovery indicators of a period (one query per table for the whole period). */
@Service
@Transactional(readOnly = true)
public class CollectionCalendarService {

    /** At most a quarter at once: the calendar shows a month, the indicators a period of the dashboard. */
    static final int MAX_DAYS = 93;

    private final CollectionEntryRepository collections;
    private final DailyPointRepository points;
    private final DriverAssignmentRepository assignments;
    private final DriverRepository drivers;
    private final VehicleRepository vehicles;
    private final CollectionPolicyService policies;
    private final OperationsSettingsService operations;
    private final OrganizationService organisations;

    public CollectionCalendarService(CollectionEntryRepository collections, DailyPointRepository points,
                                     DriverAssignmentRepository assignments, DriverRepository drivers,
                                     VehicleRepository vehicles, CollectionPolicyService policies,
                                     OperationsSettingsService operations, OrganizationService organisations) {
        this.collections = collections;
        this.points = points;
        this.assignments = assignments;
        this.drivers = drivers;
        this.vehicles = vehicles;
        this.policies = policies;
        this.operations = operations;
        this.organisations = organisations;
    }

    public CalendarView period(LocalDate from, LocalDate to) {
        if (to.isBefore(from) || from.plusDays(MAX_DAYS).isBefore(to)) {
            throw ValidationException.of(FieldError.of("to", "calendar.period.range", MAX_DAYS));
        }
        OrganizationEntity org = organisations.current();
        CollectionPolicy policy = policies.current();
        CollectionCalendar.Month month = month(org, from, to);
        return new CalendarView(from, to, month.rows(), month.summary(), policy.objective().basisPoints(),
                policy.redThreshold().basisPoints(), org.getCurrency());
    }

    /** Rows and indicators of any period (the dashboard asks for twelve months or the whole history). */
    public CollectionCalendar.Month month(OrganizationEntity org, LocalDate from, LocalDate to) {
        CurrencyUnit currency = org.currencyUnit();
        CollectionPolicy policy = policies.current();
        OperationsSettings ops = operations.current();
        LocalDate today = organisations.today(org);
        Map<Long, Vehicle> vehicleById = vehicles.findByOrganisationIdOrderByRegistrationAsc(org.getId()).stream()
                .collect(Collectors.toMap(VehicleEntity::getId, v -> v.toDomain(currency)));
        Map<Long, String> driverNames = drivers.findByOrganisationIdOrderByLastNameAscFirstNameAsc(org.getId()).stream()
                .collect(Collectors.toMap(DriverEntity::getId, DriverEntity::displayName));
        Map<Long, List<DriverAssignment>> byDriver = assignments.findByOrganisationIdOrderByStartDateDesc(org.getId())
                .stream()
                .filter(a -> !a.getStartDate().isAfter(to) && (a.getEndDate() == null || !a.getEndDate().isBefore(from)))
                .map(a -> a.toDomain(currency))
                .collect(Collectors.groupingBy(DriverAssignment::driverId));
        Set<Long> driverIds = new LinkedHashSet<>(byDriver.keySet());
        Map<Long, Map<LocalDate, CalendarDays.Received>> received = new HashMap<>();
        for (CollectionEntryEntity c : collections.findByOrganisationIdAndDateBetweenOrderByDateDescIdDesc(
                org.getId(), from, to)) {
            driverIds.add(c.getDriverId());
            received.computeIfAbsent(c.getDriverId(), k -> new HashMap<>()).merge(c.getDate(),
                    new CalendarDays.Received(c.signed(), c.getKind() == CollectionKind.COLLECTION ? 1 : 0),
                    (a, b) -> new CalendarDays.Received(a.amount() + b.amount(), a.entries() + b.entries()));
        }
        Map<Long, Map<LocalDate, DailyPoint>> pointed = new HashMap<>();
        for (DailyPointEntity p : points.findByOrganisationIdAndDateBetween(org.getId(), from, to)) {
            driverIds.add(p.getDriverId());
            pointed.computeIfAbsent(p.getDriverId(), k -> new HashMap<>()).put(p.getDate(), p.toDomain(currency));
        }
        List<CollectionCalendar.DriverRow> rows = new ArrayList<>();
        for (Long driverId : driverIds) {
            List<CollectionCalendar.DayInput> days = CalendarDays.of(from, to, byDriver.getOrDefault(driverId, List.of()),
                    vehicleById, ops, policy, pointed.getOrDefault(driverId, Map.of()),
                    received.getOrDefault(driverId, Map.of()));
            rows.add(CollectionCalendar.row(driverId, driverNames.getOrDefault(driverId, "#" + driverId), days, today,
                    policy));
        }
        rows.sort(Comparator.comparing(CollectionCalendar.DriverRow::label, String.CASE_INSENSITIVE_ORDER));
        return new CollectionCalendar.Month(List.copyOf(rows), CollectionCalendar.summarize(rows));
    }
}
