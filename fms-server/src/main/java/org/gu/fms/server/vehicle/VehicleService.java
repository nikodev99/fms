package org.gu.fms.server.vehicle;

import com.globalunderscore.subscription.spring.SubscriptionGuard;
import com.globalunderscore.subscription.spring.aop.RequiresWritableSubscription;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.vehicle.Vehicle;
import org.gu.fms.domain.vehicle.VehicleRules;
import org.gu.fms.domain.vehicle.VehicleStatus;
import org.gu.fms.server.fund.FundService;
import org.gu.fms.server.platform.error.NotFoundException;
import org.gu.fms.server.platform.error.StaleDataException;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.settings.ModuleArea;
import org.gu.fms.server.settings.SettingsAccess;
import org.gu.fms.server.subscription.ActiveVehiclesMeter;
import org.gu.fms.server.subscription.FmsFeatures;
import org.gu.fms.server.vehicle.api.VehicleRequest;
import org.gu.fms.server.vehicle.api.VehicleView;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * "Manage vehicles" use case, the SaaS twin of the desktop VehicleService: same domain rules (VehicleRules),
 * plus what depends on the database (unique registration, category of the organisation), the plan limit,
 * and the audit trace in the same transaction.
 */
@Service
@Transactional(readOnly = true)
public class VehicleService {

    static final String AUDIT_TYPE = "vehicle";

    private final VehicleRepository vehicles;
    private final VehicleCategoryRepository categories;
    private final OrganizationService organisations;
    private final SubscriptionGuard subscription;
    private final AuditLog audit;
    private final Clock clock;
    private final SettingsAccess access;

    /** The km provisions follow a higher mileage (ADR SaaS-009); resolved at use. */
    private final org.springframework.beans.factory.ObjectProvider<FundService> funds;

    public VehicleService(VehicleRepository vehicles, VehicleCategoryRepository categories,
                          OrganizationService organisations, SubscriptionGuard subscription, AuditLog audit,
                          Clock clock, SettingsAccess access,
                          org.springframework.beans.factory.ObjectProvider<FundService> funds) {
        this.funds = funds;
        this.vehicles = vehicles;
        this.categories = categories;
        this.organisations = organisations;
        this.subscription = subscription;
        this.audit = audit;
        this.clock = clock;
        this.access = access;
    }

    /**
     * Vehicles of the organisation, optionally filtered by status and by text (registration, make, model).
     * No paging in this first slice: fleets have tens of vehicles, not thousands.
     */
    public List<VehicleView> list(String query, VehicleStatus status) {
        OrganizationEntity org = organisations.current();
        Map<Long, String> categoryNames = categoryNames(org.getId());
        String q = query == null || query.isBlank() ? null : query.strip().toLowerCase(Locale.ROOT);
        return vehicles.findByOrganisationIdOrderByRegistrationAsc(org.getId()).stream()
                .filter(v -> status == null || v.getStatus() == status)
                .filter(v -> q == null || matches(v, q))
                .map(v -> VehicleView.of(v, categoryNames.get(v.getCategoryId()), org.getCurrency()))
                .toList();
    }

    public VehicleView get(long id) {
        OrganizationEntity org = organisations.current();
        VehicleEntity entity = load(id, org.getId());
        return view(entity, org);
    }

    @Transactional
    @RequiresWritableSubscription
    public VehicleView create(VehicleRequest request) {
        access.requireEdit(ModuleArea.FLEET);
        OrganizationEntity org = organisations.current();
        CurrencyUnit currency = org.currencyUnit();
        Vehicle vehicle = VehicleRules.normalize(request.toDomain(null, 0, currency));

        List<FieldError> errors = new ArrayList<>(VehicleRules.validate(vehicle, organisations.today(org)));
        if (vehicle.registration() != null
                && vehicles.existsByOrganisationIdAndRegistration(org.getId(), vehicle.registration())) {
            errors.add(registrationTaken(vehicle));
        }
        checkCategory(org.getId(), vehicle.categoryId(), null, errors);
        ValidationException.throwIfAny(errors);
        if (vehicle.repairThreshold() != null) {
            subscription.requireFeature(FmsFeatures.REPAIR_THRESHOLD);
        }

        if (VehicleFleetRules.countsTowardLimit(vehicle.status())) {
            subscription.ensureWithinLimit(ActiveVehiclesMeter.KEY.value(), 1);
        }

        Instant now = clock.instant();
        VehicleEntity entity = new VehicleEntity(org.getId(), now);
        entity.apply(vehicle, now);
        entity = saveAndFlush(entity, vehicle);

        VehicleView view = view(entity, org);
        audit.created(AUDIT_TYPE, entity.getId(), view);
        return view;
    }

    @Transactional
    @RequiresWritableSubscription
    public VehicleView update(long id, VehicleRequest request) {
        access.requireEdit(ModuleArea.FLEET);
        OrganizationEntity org = organisations.current();
        VehicleEntity entity = load(id, org.getId());
        if (request.version() == null || request.version() != entity.getVersion()) {
            throw new StaleDataException(AUDIT_TYPE, id, request.version() == null ? -1 : request.version());
        }
        VehicleView before = view(entity, org);
        VehicleStatus previousStatus = entity.getStatus();
        Long previousCategory = entity.getCategoryId();
        Long previousMileage = entity.getCurrentMileage();

        Vehicle vehicle = VehicleRules.normalize(request.toDomain(id, entity.getVersion(), org.currencyUnit()));
        List<FieldError> errors = new ArrayList<>(VehicleRules.validate(vehicle, organisations.today(org)));
        if (vehicle.registration() != null
                && vehicles.existsByOrganisationIdAndRegistrationAndIdNot(org.getId(), vehicle.registration(), id)) {
            errors.add(registrationTaken(vehicle));
        }
        checkCategory(org.getId(), vehicle.categoryId(), previousCategory, errors);
        ValidationException.throwIfAny(errors);
        // Repair threshold = Standard (decision of 06/12/2026). After a downgrade the stored threshold stays as is.
        if (!Objects.equals(vehicle.repairThreshold(), entity.toDomain(org.currencyUnit()).repairThreshold())) {
            subscription.requireFeature(FmsFeatures.REPAIR_THRESHOLD);
        }

        // Returning to the fleet (e.g. INACTIVE -> ACTIVE) takes a slot of the plan again.
        if (!VehicleFleetRules.countsTowardLimit(previousStatus) && VehicleFleetRules.countsTowardLimit(vehicle.status())) {
            subscription.ensureWithinLimit(ActiveVehiclesMeter.KEY.value(), 1);
        }

        entity.apply(vehicle, clock.instant());
        entity = saveAndFlush(entity, vehicle);
        mileageRaised(org, entity, previousMileage);

        VehicleView after = view(entity, org);
        audit.updated(AUDIT_TYPE, id, before, after, null);
        return after;
    }

    /**
     * Status change decided by the application, not by the vehicle form: "out of service" from a critical alert
     * (IMMOBILISED for a document, UNDER_MAINTENANCE for an overdue service). Same audit as a form update; the caller
     * has checked the role. Returns the registration.
     */
    @Transactional
    public String changeStatus(long id, VehicleStatus status, String reason) {
        OrganizationEntity org = organisations.current();
        VehicleEntity entity = load(id, org.getId());
        if (entity.getStatus() == status) {
            return entity.getRegistration();
        }
        VehicleView before = view(entity, org);
        entity.apply(entity.toDomain(org.currencyUnit()).withStatus(status), clock.instant());
        entity = vehicles.saveAndFlush(entity);
        audit.updated(AUDIT_TYPE, id, before, view(entity, org), reason);
        return entity.getRegistration();
    }

    /**
     * Mileage read during an intervention: raised when higher than the known one, never lowered (desktop
     * MaintenanceEventService). Audited with the intervention as the reason.
     */
    @Transactional
    public void raiseMileage(long id, long mileage, String reason) {
        OrganizationEntity org = organisations.current();
        VehicleEntity entity = load(id, org.getId());
        if (entity.getCurrentMileage() != null && entity.getCurrentMileage() >= mileage) {
            return;
        }
        VehicleView before = view(entity, org);
        Long previousMileage = entity.getCurrentMileage();
        entity.apply(entity.toDomain(org.currencyUnit()).withMileage(mileage), clock.instant());
        entity = vehicles.saveAndFlush(entity);
        audit.updated(AUDIT_TYPE, id, before, view(entity, org), reason);
        mileageRaised(org, entity, previousMileage);
    }

    /** A higher mileage: the provisions per km take their share (no first reading: nothing to measure from). */
    private void mileageRaised(OrganizationEntity org, VehicleEntity entity, Long previous) {
        Long now = entity.getCurrentMileage();
        if (previous == null || now == null || now <= previous) {
            return;
        }
        FundService service = funds.getIfAvailable();
        if (service != null) {
            service.allocateKm(org, entity.getId(), organisations.today(org), previous, now, entity.getRegistration());
        }
    }

    // ------------------------------------------------------------------ internals

    /**
     * The category must belong to the organisation. A deactivated category stays valid for a vehicle that already
     * had it, but cannot be chosen for a new vehicle or a category change (same rule as the desktop).
     */
    private void checkCategory(long organisationId, Long categoryId, Long previousCategoryId, List<FieldError> errors) {
        if (categoryId == null) {
            return;
        }
        var category = categories.findByIdAndOrganisationId(categoryId, organisationId);
        if (category.isEmpty()) {
            errors.add(FieldError.of("categoryId", "vehicle.category.unknown"));
            return;
        }
        boolean unchanged = categoryId.equals(previousCategoryId);
        if (!category.get().isActive() && !unchanged) {
            errors.add(FieldError.of("categoryId", "vehicle.category.inactive", category.get().getName()));
        }
    }

    /** Safety net: the unique constraint answers if two requests register the same plate at the same time. */
    private VehicleEntity saveAndFlush(VehicleEntity entity, Vehicle vehicle) {
        try {
            return vehicles.saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            String cause = String.valueOf(e.getMostSpecificCause().getMessage());
            if (cause.contains("vehicle_registration_uq")) {
                throw ValidationException.of(registrationTaken(vehicle));
            }
            throw e;
        }
    }

    private static FieldError registrationTaken(Vehicle vehicle) {
        return FieldError.of("registration", "vehicle.registration.taken", vehicle.registration());
    }

    private VehicleEntity load(long id, long organisationId) {
        return vehicles.findByIdAndOrganisationId(id, organisationId)
                .orElseThrow(() -> new NotFoundException(AUDIT_TYPE, id));
    }

    private VehicleView view(VehicleEntity entity, OrganizationEntity org) {
        String categoryName = categories.findByIdAndOrganisationId(entity.getCategoryId(), org.getId())
                .map(VehicleCategoryEntity::getName).orElse(null);
        return VehicleView.of(entity, categoryName, org.getCurrency());
    }

    private Map<Long, String> categoryNames(long organisationId) {
        return categories.findByOrganisationIdOrderBySortOrderAscNameAsc(organisationId).stream()
                .collect(Collectors.toMap(VehicleCategoryEntity::getId, VehicleCategoryEntity::getName,
                        (a, _) -> a));
    }

    private static boolean matches(VehicleEntity v, String q) {
        return contains(v.getRegistration(), q) || contains(v.getMake(), q) || contains(v.getModel(), q);
    }

    private static boolean contains(String value, String q) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(q);
    }
}