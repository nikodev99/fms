package org.gu.fms.server.main;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.fleet.FleetPreferences;
import org.gu.fms.domain.maintenance.DueStatus;
import org.gu.fms.domain.maintenance.MaintenanceEvent;
import org.gu.fms.domain.maintenance.MaintenancePlan;
import org.gu.fms.domain.maintenance.MaintenancePlanRules;
import org.gu.fms.server.main.api.MaintenancePlanRequest;
import org.gu.fms.server.main.api.MaintenancePlanView;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.error.NotFoundException;
import org.gu.fms.server.platform.error.StaleDataException;
import org.gu.fms.server.settings.FleetPreferencesService;
import org.gu.fms.server.settings.ModuleArea;
import org.gu.fms.server.settings.SettingsAccess;
import org.gu.fms.server.vehicle.VehicleEntity;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Maintenance plans, the SaaS twin of the desktop MaintenancePlanService: one active plan per vehicle and type; the
 * due date is computed from the interventions ({@link MaintenancePlanRules#withHistory}), nothing is copied back.
 * {@link #schedule} is also what the alerts read.
 */
@Service
@Transactional(readOnly = true)
public class MaintenancePlanService {

    static final String AUDIT_TYPE = "maintenance_plan";

    private final MaintenancePlanRepository plans;
    private final MaintenanceEventRepository events;
    private final MaintenanceTypeRepository types;
    private final VehicleRepository vehicles;
    private final FleetPreferencesService preferences;
    private final OrganizationService organisations;
    private final SettingsAccess access;
    private final AuditLog audit;
    private final Clock clock;

    public MaintenancePlanService(MaintenancePlanRepository plans, MaintenanceEventRepository events,
                                  MaintenanceTypeRepository types, VehicleRepository vehicles,
                                  FleetPreferencesService preferences, OrganizationService organisations,
                                  SettingsAccess access, AuditLog audit, Clock clock) {
        this.plans = plans;
        this.events = events;
        this.types = types;
        this.vehicles = vehicles;
        this.preferences = preferences;
        this.organisations = organisations;
        this.access = access;
        this.audit = audit;
        this.clock = clock;
    }

    /** A plan, completed with the history and its due status on the organisation's today. */
    public record ScheduledPlan(MaintenancePlan plan, MaintenancePlan effective, DueStatus status, VehicleEntity vehicle,
                                MaintenanceTypeEntity type) {
    }

    /** Every plan of the organisation with its computed due date, most urgent first. */
    public List<ScheduledPlan> schedule() {
        OrganizationEntity org = organisations.current();
        FleetPreferences prefs = preferences.current();
        LocalDate today = organisations.today(org);
        Map<Long, VehicleEntity> vehicleById = vehicles.findByOrganisationIdOrderByRegistrationAsc(org.getId())
                .stream().collect(Collectors.toMap(VehicleEntity::getId, Function.identity()));
        Map<Long, MaintenanceTypeEntity> typeById = types.findByOrganisationIdOrderByKindAscNameAsc(org.getId())
                .stream().collect(Collectors.toMap(MaintenanceTypeEntity::getId, Function.identity()));
        List<MaintenanceEvent> history = events.findByOrganisationIdOrderByDateDescIdDesc(org.getId()).stream()
                .map(e -> e.toDomain(org.currencyUnit())).toList();
        List<ScheduledPlan> result = new ArrayList<>();
        for (MaintenancePlanEntity entity : plans.findByOrganisationId(org.getId())) {
            MaintenancePlan plan = entity.toDomain(org.currencyUnit());
            VehicleEntity vehicle = vehicleById.get(plan.vehicleId());
            if (vehicle == null) {
                continue;
            }
            MaintenancePlan effective = MaintenancePlanRules.withHistory(plan, history, vehicle.getServiceDate());
            DueStatus status = MaintenancePlanRules.status(effective, today, vehicle.getCurrentMileage(),
                    prefs.maintenanceAlertDays(), prefs.maintenanceAlertKm());
            result.add(new ScheduledPlan(plan, effective, status, vehicle, typeById.get(plan.typeId())));
        }
        result.sort(Comparator.comparing(ScheduledPlan::status)
                .thenComparing(p -> p.effective().nextDueDate(), Comparator.nullsLast(Comparator.naturalOrder())));
        return result;
    }

    public List<MaintenancePlanView> list(Long vehicleId) {
        return schedule().stream()
                .filter(p -> vehicleId == null || p.plan().vehicleId().equals(vehicleId))
                .map(MaintenancePlanService::view)
                .toList();
    }

    @Transactional
    public MaintenancePlanView create(MaintenancePlanRequest request) {
        access.requireEdit(ModuleArea.FLEET);
        OrganizationEntity org = organisations.current();
        MaintenancePlan plan = MaintenancePlanRules.normalize(toDomain(request, null, 0));
        List<FieldError> errors = new ArrayList<>(MaintenancePlanRules.validate(plan, organisations.today(org)));
        check(org, plan, errors);
        ValidationException.throwIfAny(errors);

        Instant now = clock.instant();
        MaintenancePlanEntity entity = new MaintenancePlanEntity(org.getId(), now);
        entity.apply(plan, now);
        entity = saveAndFlush(entity);
        MaintenancePlanView view = viewOf(entity.getId());
        audit.created(AUDIT_TYPE, entity.getId(), view);
        return view;
    }

    @Transactional
    public MaintenancePlanView update(long id, MaintenancePlanRequest request) {
        access.requireEdit(ModuleArea.FLEET);
        OrganizationEntity org = organisations.current();
        MaintenancePlanEntity entity = plans.findByIdAndOrganisationId(id, org.getId())
                .orElseThrow(() -> new NotFoundException(AUDIT_TYPE, id));
        if (request.version() == null || request.version() != entity.getVersion()) {
            throw new StaleDataException(AUDIT_TYPE, id, request.version() == null ? -1 : request.version());
        }
        MaintenancePlanView before = viewOf(id);
        MaintenancePlan plan = MaintenancePlanRules.normalize(toDomain(request, id, entity.getVersion()));
        List<FieldError> errors = new ArrayList<>(MaintenancePlanRules.validate(plan, organisations.today(org)));
        check(org, plan, errors);
        ValidationException.throwIfAny(errors);

        entity.apply(plan, clock.instant());
        saveAndFlush(entity);
        MaintenancePlanView after = viewOf(id);
        audit.updated(AUDIT_TYPE, id, before, after, null);
        return after;
    }

    // ------------------------------------------------------------------ internals

    private void check(OrganizationEntity org, MaintenancePlan p, List<FieldError> errors) {
        if (p.vehicleId() != null && vehicles.findByIdAndOrganisationId(p.vehicleId(), org.getId()).isEmpty()) {
            errors.add(FieldError.of("vehicleId", "maintenance.vehicle.unknown"));
        }
        if (p.typeId() != null && types.findByIdAndOrganisationId(p.typeId(), org.getId()).isEmpty()) {
            errors.add(FieldError.of("typeId", "maintenance.type.unknown"));
        }
        if (p.active() && p.vehicleId() != null && p.typeId() != null) {
            boolean duplicate = p.id() == null
                    ? plans.existsByOrganisationIdAndVehicleIdAndTypeIdAndActiveTrue(org.getId(), p.vehicleId(), p.typeId())
                    : plans.existsByOrganisationIdAndVehicleIdAndTypeIdAndActiveTrueAndIdNot(org.getId(), p.vehicleId(),
                    p.typeId(), p.id());
            if (duplicate) {
                errors.add(FieldError.of("typeId", "maintenancePlan.duplicate"));
            }
        }
    }

    private MaintenancePlanEntity saveAndFlush(MaintenancePlanEntity entity) {
        try {
            return plans.saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            if (String.valueOf(e.getMostSpecificCause().getMessage()).contains("maintenance_plan_active_uq")) {
                throw ValidationException.of(FieldError.of("typeId", "maintenancePlan.duplicate"));
            }
            throw e;
        }
    }

    private MaintenancePlanView viewOf(long id) {
        return schedule().stream().filter(p -> p.plan().id() == id).findFirst().map(MaintenancePlanService::view)
                .orElseThrow(() -> new NotFoundException(AUDIT_TYPE, id));
    }

    static MaintenancePlan toDomain(MaintenancePlanRequest r, Long id, long version) {
        return new MaintenancePlan(id, version, r.vehicleId(), r.typeId(), r.intervalDays(), r.intervalKm(),
                r.lastDoneDate(), r.lastDoneKm(), !Boolean.FALSE.equals(r.active()), r.notes());
    }

    static MaintenancePlanView view(ScheduledPlan s) {
        MaintenancePlan p = s.plan();
        MaintenancePlan e = s.effective();
        return new MaintenancePlanView(p.id(), p.version(), p.vehicleId(), s.vehicle().getRegistration(),
                s.vehicle().getStatus(), s.vehicle().getCurrentMileage(), p.typeId(),
                s.type() == null ? "?" : s.type().getName(), p.intervalDays(), p.intervalKm(), p.lastDoneDate(),
                p.lastDoneKm(), p.active(), p.notes(), e.lastDoneDate(), e.lastDoneKm(), e.nextDueDate(), e.nextDueKm(),
                s.status());
    }
}
