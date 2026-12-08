package org.gu.fms.server.main;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.maintenance.MaintenanceEvent;
import org.gu.fms.domain.maintenance.MaintenanceEventRules;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.main.api.CancelRequest;
import org.gu.fms.server.main.api.MaintenanceEventRequest;
import org.gu.fms.server.main.api.MaintenanceEventView;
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
import org.gu.fms.server.vehicle.VehicleService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Interventions (service and repair), the SaaS twin of the desktop MaintenanceEventService. In the same transaction:
 * the nature is copied from the type; the vehicle's mileage is raised when the one read is higher (never lowered),
 * with its own audit trace. Plans are not touched: their due date is recomputed from the interventions. Never
 * deleted: cancelled with a reason, then frozen. The payment is not recorded yet (Treasury module).
 */
@Service
@Transactional(readOnly = true)
public class MaintenanceEventService {

    static final String AUDIT_TYPE = "maintenance_event";

    private final MaintenanceEventRepository events;
    private final MaintenanceTypeRepository types;
    private final VehicleRepository vehicles;
    private final VehicleService vehicleService;
    private final OrganizationService organisations;
    private final SettingsAccess access;
    private final AuditLog audit;
    private final Clock clock;

    public MaintenanceEventService(MaintenanceEventRepository events, MaintenanceTypeRepository types,
                                   VehicleRepository vehicles, VehicleService vehicleService,
                                   OrganizationService organisations, SettingsAccess access, AuditLog audit,
                                   Clock clock) {
        this.events = events;
        this.types = types;
        this.vehicles = vehicles;
        this.vehicleService = vehicleService;
        this.organisations = organisations;
        this.access = access;
        this.audit = audit;
        this.clock = clock;
    }

    public List<MaintenanceEventView> list(Long vehicleId) {
        OrganizationEntity org = organisations.current();
        List<MaintenanceEventEntity> rows = vehicleId == null
                ? events.findByOrganisationIdOrderByDateDescIdDesc(org.getId())
                : events.findByOrganisationIdAndVehicleIdOrderByDateDescIdDesc(org.getId(), vehicleId);
        Names names = names(org.getId());
        return rows.stream().map(e -> view(e, names, org)).toList();
    }

    @Transactional
    public MaintenanceEventView create(MaintenanceEventRequest request) {
        access.requireEdit(ModuleArea.FLEET);
        OrganizationEntity org = organisations.current();
        MaintenanceEvent event = MaintenanceEventRules.normalize(toDomain(request, null, 0,
                MaintenanceEvent.MaintenanceEventStatus.RECORDED, null, org.currencyUnit()));
        List<FieldError> errors = new ArrayList<>(MaintenanceEventRules.validate(event, organisations.today(org)));
        Optional<MaintenanceTypeEntity> type = check(org, event, null, errors);
        ValidationException.throwIfAny(errors);
        event = event.withKind(type.orElseThrow().getKind());

        Instant now = clock.instant();
        MaintenanceEventEntity entity = new MaintenanceEventEntity(org.getId(), event.vehicleId(), now);
        entity.apply(event, now);
        entity = events.saveAndFlush(entity);
        afterWrite(entity, org);
        MaintenanceEventView view = view(entity, names(org.getId()), org);
        audit.created(AUDIT_TYPE, entity.getId(), view);
        return view;
    }

    @Transactional
    public MaintenanceEventView update(long id, MaintenanceEventRequest request) {
        access.requireEdit(ModuleArea.FLEET);
        OrganizationEntity org = organisations.current();
        MaintenanceEventEntity entity = load(id, org.getId(), request.version());
        MaintenanceEvent before = entity.toDomain(org.currencyUnit());
        MaintenanceEventView beforeView = view(entity, names(org.getId()), org);
        MaintenanceEvent event = MaintenanceEventRules.normalize(toDomain(request, id, entity.getVersion(),
                before.status(), before.cancelReason(), org.currencyUnit()));
        List<FieldError> errors = new ArrayList<>(MaintenanceEventRules.validate(event, organisations.today(org)));
        errors.addAll(MaintenanceEventRules.validateChange(before, event));
        Optional<MaintenanceTypeEntity> type = check(org, event, before, errors);
        ValidationException.throwIfAny(errors);
        // Nature copied from the type when the type changes, kept otherwise (renaming a type changes nothing past).
        event = event.withKind(Objects.equals(before.typeId(), event.typeId()) ? before.kind()
                : type.orElseThrow().getKind());

        entity.apply(event, clock.instant());
        entity = events.saveAndFlush(entity);
        afterWrite(entity, org);
        MaintenanceEventView after = view(entity, names(org.getId()), org);
        audit.updated(AUDIT_TYPE, id, beforeView, after, null);
        return after;
    }

    /** Cancels an intervention recorded by mistake: kept, no longer counted, frozen. */
    @Transactional
    public MaintenanceEventView cancel(long id, CancelRequest request) {
        access.requireEdit(ModuleArea.FLEET);
        OrganizationEntity org = organisations.current();
        MaintenanceEventEntity entity = load(id, org.getId(), request.version());
        MaintenanceEvent before = entity.toDomain(org.currencyUnit());
        MaintenanceEventView beforeView = view(entity, names(org.getId()), org);
        MaintenanceEvent cancelled = MaintenanceEventRules.normalize(new MaintenanceEvent(before.id(),
                before.version(), before.vehicleId(), before.typeId(), before.kind(), before.date(), before.mileage(),
                before.description(), before.supplier(), before.cost(), MaintenanceEvent.MaintenanceEventStatus.CANCELLED,
                request.reason(), before.notes()));
        List<FieldError> errors = new ArrayList<>(MaintenanceEventRules.validateChange(before, cancelled));
        errors.addAll(MaintenanceEventRules.validate(cancelled, organisations.today(org)).stream()
                .filter(e -> "cancelReason".equals(e.field())).toList());
        ValidationException.throwIfAny(errors);

        entity.apply(cancelled, clock.instant());
        entity = events.saveAndFlush(entity);
        MaintenanceEventView after = view(entity, names(org.getId()), org);
        audit.updated(AUDIT_TYPE, id, beforeView, after, "cancelled");
        return after;
    }

    // ------------------------------------------------------------------ internals

    private Optional<MaintenanceTypeEntity> check(OrganizationEntity org, MaintenanceEvent e, MaintenanceEvent before,
                                                  List<FieldError> errors) {
        if (e.vehicleId() != null && vehicles.findByIdAndOrganisationId(e.vehicleId(), org.getId()).isEmpty()) {
            errors.add(FieldError.of("vehicleId", "maintenance.vehicle.unknown"));
        }
        if (e.typeId() == null) {
            return Optional.empty();
        }
        Optional<MaintenanceTypeEntity> type = types.findByIdAndOrganisationId(e.typeId(), org.getId());
        boolean typeChanged = before == null || !Objects.equals(before.typeId(), e.typeId());
        if (type.isEmpty()) {
            errors.add(FieldError.of("typeId", "maintenance.type.unknown"));
        } else if (typeChanged && !type.get().isActive()) {
            errors.add(FieldError.of("typeId", "maintenance.type.inactive", type.get().getName()));
        }
        return type;
    }

    /** Mileage read: raises the vehicle's when higher (never lowers it). */
    private void afterWrite(MaintenanceEventEntity saved, OrganizationEntity org) {
        MaintenanceEvent e = saved.toDomain(org.currencyUnit());
        if (e.counts() && e.mileage() != null) {
            vehicleService.raiseMileage(e.vehicleId(), e.mileage(), AUDIT_TYPE + "#" + saved.getId());
        }
    }

    private MaintenanceEventEntity load(long id, long organisationId, Long version) {
        MaintenanceEventEntity entity = events.findByIdAndOrganisationId(id, organisationId)
                .orElseThrow(() -> new NotFoundException(AUDIT_TYPE, id));
        if (version == null || version != entity.getVersion()) {
            throw new StaleDataException(AUDIT_TYPE, id, version == null ? -1 : version);
        }
        return entity;
    }

    static MaintenanceEvent toDomain(MaintenanceEventRequest r, Long id, long version, MaintenanceEvent.MaintenanceEventStatus status,
                                     String cancelReason, CurrencyUnit currency) {
        return new MaintenanceEvent(id, version, r.vehicleId(), r.typeId(), null, r.date(), r.mileage(),
                r.description(), r.supplier(), Inputs.money(r.cost(), currency), status, cancelReason, r.notes());
    }

    private record Names(Map<Long, String> vehicles, Map<Long, String> types) {
    }

    private Names names(long organisationId) {
        return new Names(
                vehicles.findByOrganisationIdOrderByRegistrationAsc(organisationId).stream()
                        .collect(Collectors.toMap(VehicleEntity::getId, VehicleEntity::getRegistration, (a, b) -> a)),
                types.findByOrganisationIdOrderByKindAscNameAsc(organisationId).stream()
                        .collect(Collectors.toMap(MaintenanceTypeEntity::getId, MaintenanceTypeEntity::getName,
                                (a, b) -> a)));
    }

    private static MaintenanceEventView view(MaintenanceEventEntity entity, Names names, OrganizationEntity org) {
        MaintenanceEvent e = entity.toDomain(org.currencyUnit());
        return new MaintenanceEventView(entity.getId(), entity.getVersion(), e.vehicleId(),
                names.vehicles().getOrDefault(e.vehicleId(), "?"), e.typeId(), names.types().getOrDefault(e.typeId(), "?"),
                e.kind(), e.date(), e.mileage(), e.description(), e.supplier(), e.cost().minor(), e.status(),
                e.cancelReason(), e.notes(), org.getCurrency(), entity.getCreatedAt());
    }
}
