package org.gu.fms.server.vehicle;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.vehicle.VehicleCategory;
import org.gu.fms.domain.vehicle.VehicleCategoryRules;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.platform.crud.CrudContext;
import org.gu.fms.server.platform.crud.ReferenceService;
import org.gu.fms.server.platform.crud.TenantRepository;
import org.gu.fms.server.settings.SettingsSection;
import org.gu.fms.server.tenant.TenantContext;
import org.gu.fms.server.vehicle.api.VehicleCategoryRequest;
import org.gu.fms.server.vehicle.api.VehicleCategoryView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Vehicle categories (Settings › Fleet), same rules as the desktop VehicleCategoryService: unique name (any case),
 * deletable while no vehicle uses them (foreign key {@code vehicle_category_fk}), otherwise deactivated.
 */
@Service
@Transactional(readOnly = true)
public class VehicleCategoryService extends ReferenceService<VehicleCategory, VehicleCategoryEntity, VehicleCategoryRequest, VehicleCategoryView> {

    /** Same six defaults as the desktop migration V003. */
    private static final List<String> DEFAULTS = List.of(
            "Taxi", "VTC", "Location", "Livraison", "Véhicule de société", "Autre");
    private static final List<Integer> DEFAULT_ORDER = List.of(10, 20, 30, 40, 50, 90);

    private final VehicleCategoryRepository categories;

    public VehicleCategoryService(CrudContext ctx, VehicleCategoryRepository categories) {
        super(ctx);
        this.categories = categories;
    }

    /** {@code activeOnly}: only the categories proposed for new vehicles. */
    public List<VehicleCategoryView> list(boolean activeOnly) {
        long organisationId = TenantContext.requireOrganisationId();
        return categories.findByOrganisationIdOrderBySortOrderAscNameAsc(organisationId).stream()
                .filter(c -> !activeOnly || c.isActive())
                .map(VehicleCategoryView::of)
                .toList();
    }

    /** Called when an organisation is created ({@code OrganisationDefaults}). */
    @Transactional
    public void seedDefaultsIfEmpty(long organisationId) {
        if (categories.existsByOrganisationId(organisationId)) {
            return;
        }
        Instant now = ctx.clock().instant();
        for (int i = 0; i < DEFAULTS.size(); i++) {
            categories.save(new VehicleCategoryEntity(organisationId, DEFAULTS.get(i), DEFAULT_ORDER.get(i), now));
        }
    }

    // ------------------------------------------------------------------ ReferenceService

    @Override
    protected String auditType() {
        return "vehicle_category";
    }

    @Override
    protected SettingsSection section() {
        return SettingsSection.FLEET;
    }

    @Override
    protected TenantRepository<VehicleCategoryEntity> repository() {
        return categories;
    }

    @Override
    protected List<VehicleCategoryEntity> findAll(long organisationId) {
        return categories.findByOrganisationIdOrderBySortOrderAscNameAsc(organisationId);
    }

    @Override
    protected VehicleCategory toDomain(VehicleCategoryRequest r, Long id, long version, CurrencyUnit currency) {
        return new VehicleCategory(id, version, r.name(), r.sortOrder() == null ? 0 : r.sortOrder(),
                r.active() == null || r.active(), false);
    }

    @Override
    protected VehicleCategory normalize(VehicleCategory c) {
        return VehicleCategoryRules.normalize(c);
    }

    @Override
    protected List<FieldError> validate(VehicleCategory c, OrganizationEntity org) {
        return VehicleCategoryRules.validate(c);
    }

    @Override
    protected void check(OrganizationEntity org, VehicleCategory c, VehicleCategory before, List<FieldError> errors) {
        if (c.name() == null) {
            return;
        }
        boolean taken = c.id() == null
                ? categories.existsByOrganisationIdAndNameIgnoreCase(org.getId(), c.name())
                : categories.existsByOrganisationIdAndNameIgnoreCaseAndIdNot(org.getId(), c.name(), c.id());
        if (taken) {
            errors.add(FieldError.of("name", "category.name.taken", c.name()));
        }
    }

    @Override
    protected FieldError uniqueViolation(VehicleCategory c, String databaseMessage) {
        return databaseMessage.contains("vehicle_category_name_uq")
                ? FieldError.of("name", "category.name.taken", c.name()) : null;
    }

    @Override
    protected VehicleCategoryEntity newEntity(long organisationId, Instant now) {
        return new VehicleCategoryEntity(organisationId, now);
    }

    @Override
    protected VehicleCategoryView view(VehicleCategoryEntity e, OrganizationEntity org) {
        return VehicleCategoryView.of(e);
    }
}
