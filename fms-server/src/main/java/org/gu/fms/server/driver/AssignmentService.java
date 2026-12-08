package org.gu.fms.server.driver;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.driver.AssignmentRules;
import org.gu.fms.domain.driver.DriverAssignment;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.vehicle.VehicleStatus;
import org.gu.fms.server.driver.api.AssignmentRequest;
import org.gu.fms.server.driver.api.AssignmentView;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.crud.DisplayFormats;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.error.NotFoundException;
import org.gu.fms.server.platform.error.StaleDataException;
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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Driver ↔ vehicle assignments, the SaaS twin of the desktop AssignmentService. Overlap rules in the shared domain
 * ({@link AssignmentRules}); here: the driver and the vehicle exist in the organisation and can take a new
 * assignment, parties fixed after creation, readable messages. Never deleted: ended with an end date.
 */
@Service
@Transactional(readOnly = true)
public class AssignmentService {

    static final String AUDIT_TYPE = "driver_assignment";

    private final DriverAssignmentRepository assignments;
    private final DriverRepository drivers;
    private final VehicleRepository vehicles;
    private final OrganizationService organisations;
    private final SettingsAccess access;
    private final AuditLog audit;
    private final Clock clock;

    public AssignmentService(DriverAssignmentRepository assignments, DriverRepository drivers,
                             VehicleRepository vehicles, OrganizationService organisations, SettingsAccess access,
                             AuditLog audit, Clock clock) {
        this.assignments = assignments;
        this.drivers = drivers;
        this.vehicles = vehicles;
        this.organisations = organisations;
        this.access = access;
        this.audit = audit;
        this.clock = clock;
    }

    public List<AssignmentView> list(Long driverId, Long vehicleId) {
        OrganizationEntity org = organisations.current();
        List<DriverAssignmentEntity> rows = driverId != null
                ? assignments.findByOrganisationIdAndDriverIdOrderByStartDateDesc(org.getId(), driverId)
                : vehicleId != null
                ? assignments.findByOrganisationIdAndVehicleIdOrderByStartDateDesc(org.getId(), vehicleId)
                : assignments.findByOrganisationIdOrderByStartDateDesc(org.getId());
        Names names = names(org.getId());
        LocalDate today = organisations.today(org);
        return rows.stream()
                .filter(a -> vehicleId == null || a.getVehicleId().equals(vehicleId))
                .map(a -> view(a, names, org, today))
                .toList();
    }

    @Transactional
    public AssignmentView create(AssignmentRequest request) {
        access.requireEdit(ModuleArea.FLEET);
        OrganizationEntity org = organisations.current();
        DriverAssignment a = AssignmentRules.normalize(toDomain(request, null, 0, org.currencyUnit()));
        List<FieldError> errors = new ArrayList<>(AssignmentRules.validate(a));
        check(org, a, null, errors);
        ValidationException.throwIfAny(errors);

        Instant now = clock.instant();
        DriverAssignmentEntity entity = saveAndFlush(new DriverAssignmentEntity(org.getId(), a, now));
        AssignmentView view = view(entity, names(org.getId()), org, organisations.today(org));
        audit.created(AUDIT_TYPE, entity.getId(), view);
        return view;
    }

    /** End date, expected amount and notes; driver, vehicle and role are fixed. */
    @Transactional
    public AssignmentView update(long id, AssignmentRequest request) {
        access.requireEdit(ModuleArea.FLEET);
        OrganizationEntity org = organisations.current();
        DriverAssignmentEntity entity = assignments.findByIdAndOrganisationId(id, org.getId())
                .orElseThrow(() -> new NotFoundException(AUDIT_TYPE, id));
        if (request.version() == null || request.version() != entity.getVersion()) {
            throw new StaleDataException(AUDIT_TYPE, id, request.version() == null ? -1 : request.version());
        }
        Names names = names(org.getId());
        LocalDate today = organisations.today(org);
        AssignmentView before = view(entity, names, org, today);
        DriverAssignment stored = entity.toDomain(org.currencyUnit());
        DriverAssignment a = AssignmentRules.normalize(toDomain(request, id, entity.getVersion(), org.currencyUnit()));
        List<FieldError> errors = new ArrayList<>(AssignmentRules.validate(a));
        check(org, a, stored, errors);
        ValidationException.throwIfAny(errors);

        entity.apply(a, clock.instant());
        entity = saveAndFlush(entity);
        AssignmentView after = view(entity, names, org, today);
        audit.updated(AUDIT_TYPE, id, before, after, null);
        return after;
    }

    // ------------------------------------------------------------------ internals

    private void check(OrganizationEntity org, DriverAssignment a, DriverAssignment before, List<FieldError> errors) {
        if (a.driverId() == null || a.vehicleId() == null || a.role() == null || a.startDate() == null) {
            return;                                          // already reported by the validation
        }
        if (before != null && (!Objects.equals(before.driverId(), a.driverId())
                || !Objects.equals(before.vehicleId(), a.vehicleId()) || before.role() != a.role())) {
            errors.add(FieldError.of(null, "assignment.partiesFixed"));
            return;
        }
        Optional<DriverEntity> driver = drivers.findByIdAndOrganisationId(a.driverId(), org.getId());
        Optional<VehicleEntity> vehicle = vehicles.findByIdAndOrganisationId(a.vehicleId(), org.getId());
        if (driver.isEmpty()) {
            errors.add(FieldError.of("driverId", "assignment.driver.unknown"));
        } else if (before == null && !driver.get().getStatus().canBeAssigned()) {
            errors.add(FieldError.of("driverId", "assignment.driver.notActive", driver.get().displayName()));
        }
        if (vehicle.isEmpty()) {
            errors.add(FieldError.of("vehicleId", "assignment.vehicle.unknown"));
        } else if (before == null && (vehicle.get().getStatus() == VehicleStatus.SOLD
                || vehicle.get().getStatus() == VehicleStatus.INACTIVE)) {
            errors.add(FieldError.of("vehicleId", "assignment.vehicle.retired", vehicle.get().getRegistration()));
        }
        if (driver.isEmpty() || vehicle.isEmpty()) {
            return;
        }
        List<DriverAssignment> existing = assignments.findForDriverOrVehicle(org.getId(), a.driverId(), a.vehicleId())
                .stream().map(e -> e.toDomain(org.currencyUnit())).toList();
        Names names = names(org.getId());
        for (AssignmentRules.Conflict conflict : AssignmentRules.conflicts(a, existing)) {
            DriverAssignment other = conflict.with();
            String field = conflict.kind() == AssignmentRules.Kind.VEHICLE_HAS_PRIMARY ? "vehicleId" : "driverId";
            errors.add(FieldError.of(field, conflict.kind().messageKey(), names.driver(other.driverId()),
                    names.vehicle(other.vehicleId()), DisplayFormats.date(other.startDate())));
        }
    }

    private DriverAssignmentEntity saveAndFlush(DriverAssignmentEntity entity) {
        try {
            return assignments.saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            String cause = String.valueOf(e.getMostSpecificCause().getMessage());
            if (cause.contains("driver_assignment_open_primary")) {
                throw ValidationException.of(FieldError.of("vehicleId", "assignment.openPrimaryExists"));
            }
            throw e;
        }
    }

    static DriverAssignment toDomain(AssignmentRequest r, Long id, long version, CurrencyUnit currency) {
        return new DriverAssignment(id, version, r.driverId(), r.vehicleId(), r.role(), r.startDate(), r.endDate(),
                Inputs.money(r.expectedDaily(), currency), r.notes());
    }

    private record Names(Map<Long, String> drivers, Map<Long, String> vehicles) {
        String driver(Long id) {
            return drivers.getOrDefault(id, "?");
        }

        String vehicle(Long id) {
            return vehicles.getOrDefault(id, "?");
        }
    }

    private Names names(long organisationId) {
        return new Names(
                drivers.findByOrganisationIdOrderByLastNameAscFirstNameAsc(organisationId).stream()
                        .collect(Collectors.toMap(DriverEntity::getId, DriverEntity::displayName, (x, y) -> x)),
                vehicles.findByOrganisationIdOrderByRegistrationAsc(organisationId).stream()
                        .collect(Collectors.toMap(VehicleEntity::getId, VehicleEntity::getRegistration, (x, y) -> x)));
    }

    private static AssignmentView view(DriverAssignmentEntity a, Names names, OrganizationEntity org, LocalDate today) {
        AssignmentView.State state = a.getStartDate().isAfter(today) ? AssignmentView.State.UPCOMING
                : a.getEndDate() != null && a.getEndDate().isBefore(today) ? AssignmentView.State.ENDED
                : AssignmentView.State.CURRENT;
        return new AssignmentView(a.getId(), a.getVersion(), a.getDriverId(), names.driver(a.getDriverId()),
                a.getVehicleId(), names.vehicle(a.getVehicleId()), a.getRole(), a.getStartDate(), a.getEndDate(),
                a.getExpectedDaily(), a.getNotes(), org.getCurrency(), state);
    }
}
