package org.gu.fms.server.driver;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.driver.Driver;
import org.gu.fms.domain.driver.Driver.DriverStatus;
import org.gu.fms.domain.driver.DriverRules;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.driver.api.DriverRequest;
import org.gu.fms.server.driver.api.DriverView;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.error.NotFoundException;
import org.gu.fms.server.platform.error.StaleDataException;
import org.gu.fms.server.settings.ModuleArea;
import org.gu.fms.server.settings.SettingsAccess;
import org.gu.fms.server.vehicle.VehicleEntity;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Drivers, the SaaS twin of the desktop DriverService: same rules ({@code DriverRules}), never deleted, the status
 * LEFT only once the driver's assignments are ended (no future collection can then be attributed to him by mistake).
 * Changes: owner and fleet manager ({@link ModuleArea#FLEET}).
 */
@Service
@Transactional(readOnly = true)
public class DriverService {

    static final String AUDIT_TYPE = "driver";

    private final DriverRepository drivers;
    private final DriverAssignmentRepository assignments;
    private final VehicleRepository vehicles;
    private final OrganizationService organisations;
    private final SettingsAccess access;
    private final AuditLog audit;
    private final Clock clock;

    public DriverService(DriverRepository drivers, DriverAssignmentRepository assignments, VehicleRepository vehicles,
                         OrganizationService organisations, SettingsAccess access, AuditLog audit, Clock clock) {
        this.drivers = drivers;
        this.assignments = assignments;
        this.vehicles = vehicles;
        this.organisations = organisations;
        this.access = access;
        this.audit = audit;
        this.clock = clock;
    }

    /** Drivers of the organisation, optionally filtered by status and by text (name, phone). */
    public List<DriverView> list(String query, DriverStatus status) {
        OrganizationEntity org = organisations.current();
        String q = query == null || query.isBlank() ? null : query.strip().toLowerCase(Locale.ROOT);
        Map<Long, List<DriverView.DrivenVehicle>> driven = drivenToday(org);
        return drivers.findByOrganisationIdOrderByLastNameAscFirstNameAsc(org.getId()).stream()
                .filter(d -> status == null || d.getStatus() == status)
                .filter(d -> q == null || matches(d, q))
                .map(d -> view(d, org, driven.getOrDefault(d.getId(), List.of())))
                .toList();
    }

    public DriverView get(long id) {
        OrganizationEntity org = organisations.current();
        DriverEntity entity = load(id, org.getId());
        return view(entity, org, drivenToday(org).getOrDefault(id, List.of()));
    }

    @Transactional
    public DriverView create(DriverRequest request) {
        access.requireEdit(ModuleArea.FLEET);
        OrganizationEntity org = organisations.current();
        Driver driver = DriverRules.normalize(toDomain(request, null, 0, org.currencyUnit()));
        ValidationException.throwIfAny(DriverRules.validate(driver, organisations.today(org)));

        Instant now = clock.instant();
        DriverEntity entity = new DriverEntity(org.getId(), now);
        entity.apply(driver, now);
        entity = drivers.saveAndFlush(entity);

        DriverView view = view(entity, org, List.of());
        audit.created(AUDIT_TYPE, entity.getId(), snapshot(view));
        return view;
    }

    @Transactional
    public DriverView update(long id, DriverRequest request) {
        access.requireEdit(ModuleArea.FLEET);
        OrganizationEntity org = organisations.current();
        DriverEntity entity = load(id, org.getId());
        if (request.version() == null || request.version() != entity.getVersion()) {
            throw new StaleDataException(AUDIT_TYPE, id, request.version() == null ? -1 : request.version());
        }
        DriverView before = view(entity, org, List.of());
        DriverStatus previousStatus = entity.getStatus();
        LocalDate today = organisations.today(org);

        Driver driver = DriverRules.normalize(toDomain(request, id, entity.getVersion(), org.currencyUnit()));
        List<FieldError> errors = new ArrayList<>(DriverRules.validate(driver, today));
        if (driver.status() == DriverStatus.LEFT && previousStatus != DriverStatus.LEFT) {
            long open = assignments.countOpenForDriver(org.getId(), id, today);
            if (open > 0) {
                errors.add(FieldError.of("status", "driver.status.openAssignments", open));
            }
        }
        ValidationException.throwIfAny(errors);

        entity.apply(driver, clock.instant());
        entity = drivers.saveAndFlush(entity);
        DriverView after = view(entity, org, drivenToday(org).getOrDefault(id, List.of()));
        audit.updated(AUDIT_TYPE, id, snapshot(before), snapshot(after), null);
        return after;
    }

    /**
     * Suspension decided by the application ("out of service" from a critical alert). Same audit as a form update;
     * the caller has checked the role. Returns the driver's name.
     */
    @Transactional
    public String suspend(long id, String reason) {
        OrganizationEntity org = organisations.current();
        DriverEntity entity = load(id, org.getId());
        if (entity.getStatus() != DriverStatus.ACTIVE) {
            return entity.displayName();
        }
        DriverView before = view(entity, org, List.of());
        entity.apply(entity.toDomain(org.currencyUnit()).withStatus(DriverStatus.SUSPENDED), clock.instant());
        entity = drivers.saveAndFlush(entity);
        audit.updated(AUDIT_TYPE, id, snapshot(before), snapshot(view(entity, org, List.of())), reason);
        return entity.displayName();
    }

    // ------------------------------------------------------------------ internals

    static Driver toDomain(DriverRequest r, Long id, long version, CurrencyUnit currency) {
        return new Driver(id, version, r.lastName(), r.firstName(), r.phone(), r.address(), r.idNumber(),
                r.hireDate(), r.status() == null ? DriverStatus.ACTIVE : r.status(), r.payScheme(),
                Inputs.money(r.fixedSalary(), currency), Inputs.percent("commissionRate", r.commissionRate()),
                Inputs.money(r.dailyTarget(), currency), Inputs.money(r.depositAgreed(), currency),
                Boolean.TRUE.equals(r.cnssSubject()), r.cnssNumber(), !Boolean.FALSE.equals(r.itsSubject()),
                r.maritalStatus(), r.dependentChildren(), r.notes());
    }

    private DriverEntity load(long id, long organisationId) {
        return drivers.findByIdAndOrganisationId(id, organisationId)
                .orElseThrow(() -> new NotFoundException(AUDIT_TYPE, id));
    }

    /** Vehicles driven today, per driver (assignments in progress), primary first. */
    private Map<Long, List<DriverView.DrivenVehicle>> drivenToday(OrganizationEntity org) {
        Map<Long, String> plates = vehicles.findByOrganisationIdOrderByRegistrationAsc(org.getId()).stream()
                .collect(Collectors.toMap(VehicleEntity::getId, VehicleEntity::getRegistration));
        return assignments.findActiveOn(org.getId(), organisations.today(org)).stream()
                .sorted(Comparator.comparing(DriverAssignmentEntity::getRole))
                .collect(Collectors.groupingBy(DriverAssignmentEntity::getDriverId,
                        Collectors.mapping(a -> new DriverView.DrivenVehicle(a.getVehicleId(),
                                plates.getOrDefault(a.getVehicleId(), "?"), a.getRole()), Collectors.toList())));
    }

    static DriverView view(DriverEntity e, OrganizationEntity org, List<DriverView.DrivenVehicle> vehicles) {
        Driver d = e.toDomain(org.currencyUnit());
        return new DriverView(e.getId(), e.getVersion(), d.lastName(), d.firstName(), d.displayName(), d.phone(),
                d.address(), d.idNumber(), d.hireDate(), d.status(), d.payScheme(), Inputs.minor(d.fixedSalary()),
                Inputs.value(d.commissionRate()), Inputs.minor(d.dailyTarget()), Inputs.minor(d.depositAgreed()),
                d.cnssSubject(), d.cnssNumber(), d.itsSubject(), d.maritalStatus(), d.dependentChildren(), d.notes(),
                org.getCurrency(), vehicles, e.getCreatedAt(), e.getUpdatedAt());
    }

    /** Audit snapshot: the driver's own fields (the vehicles driven are traced by the assignments). */
    private static DriverView snapshot(DriverView v) {
        return new DriverView(v.id(), v.version(), v.lastName(), v.firstName(), v.displayName(), v.phone(),
                v.address(), v.idNumber(), v.hireDate(), v.status(), v.payScheme(), v.fixedSalary(),
                v.commissionRate(), v.dailyTarget(), v.depositAgreed(), v.cnssSubject(), v.cnssNumber(),
                v.itsSubject(), v.maritalStatus(), v.dependentChildren(), v.notes(), v.currency(), List.of(),
                v.createdAt(), v.updatedAt());
    }

    private static boolean matches(DriverEntity d, String q) {
        return contains(d.getLastName(), q) || contains(d.getFirstName(), q) || contains(d.getPhone(), q)
                || contains(d.displayName(), q);
    }

    private static boolean contains(String value, String q) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(q);
    }

    /** Names by id, for the other modules' views. */
    public Map<Long, String> namesById(long organisationId) {
        return drivers.findByOrganisationIdOrderByLastNameAscFirstNameAsc(organisationId).stream()
                .collect(Collectors.toMap(DriverEntity::getId, DriverEntity::displayName, (a, b) -> a));
    }

}
