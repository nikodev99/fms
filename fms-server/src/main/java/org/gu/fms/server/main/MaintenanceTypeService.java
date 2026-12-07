package org.gu.fms.server.main;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.maintenance.MaintenanceType;
import org.gu.fms.domain.maintenance.MaintenanceTypeRules;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.main.api.MaintenanceTypeRequest;
import org.gu.fms.server.main.api.MaintenanceTypeView;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.platform.crud.CrudContext;
import org.gu.fms.server.platform.crud.ReferenceService;
import org.gu.fms.server.platform.crud.TenantRepository;
import org.gu.fms.server.settings.SettingsSection;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Maintenance types (Settings › Fleet), same rules as the desktop MaintenanceTypeService. Changing the kind
 * (service / repair) of a type does not rewrite past interventions: each keeps the kind recorded when entered.
 */
@Service
@Transactional(readOnly = true)
public class MaintenanceTypeService
        extends ReferenceService<MaintenanceType, MaintenanceTypeEntity, MaintenanceTypeRequest, MaintenanceTypeView> {

    private final MaintenanceTypeRepository types;

    public MaintenanceTypeService(CrudContext ctx, MaintenanceTypeRepository types) {
        super(ctx);
        this.types = types;
    }

    @Override
    protected String auditType() {
        return "maintenance_type";
    }

    @Override
    protected SettingsSection section() {
        return SettingsSection.FLEET;
    }

    @Override
    protected TenantRepository<MaintenanceTypeEntity> repository() {
        return types;
    }

    @Override
    protected List<MaintenanceTypeEntity> findAll(long organisationId) {
        return types.findByOrganisationIdOrderByKindAscNameAsc(organisationId);
    }

    @Override
    protected MaintenanceType toDomain(MaintenanceTypeRequest r, Long id, long version, CurrencyUnit currency) {
        return new MaintenanceType(id, version, r.name(), r.kind(), r.defaultIntervalDays(), r.defaultIntervalKm(),
                r.active() == null || r.active());
    }

    @Override
    protected MaintenanceType normalize(MaintenanceType t) {
        return MaintenanceTypeRules.normalize(t);
    }

    @Override
    protected List<FieldError> validate(MaintenanceType t, OrganizationEntity org) {
        return MaintenanceTypeRules.validate(t);
    }

    @Override
    protected void check(OrganizationEntity org, MaintenanceType t, MaintenanceType before, List<FieldError> errors) {
        if (t.name() == null) {
            return;
        }
        boolean taken = t.id() == null
                ? types.existsByOrganisationIdAndNameIgnoreCase(org.getId(), t.name())
                : types.existsByOrganisationIdAndNameIgnoreCaseAndIdNot(org.getId(), t.name(), t.id());
        if (taken) {
            errors.add(FieldError.of("name", "maintenanceType.name.taken", t.name()));
        }
    }

    @Override
    protected FieldError uniqueViolation(MaintenanceType t, String databaseMessage) {
        return databaseMessage.contains("maintenance_type_name_uq")
                ? FieldError.of("name", "maintenanceType.name.taken", t.name()) : null;
    }

    @Override
    protected MaintenanceTypeEntity newEntity(long organisationId, Instant now) {
        return new MaintenanceTypeEntity(organisationId, now);
    }

    @Override
    protected MaintenanceTypeView view(MaintenanceTypeEntity e, OrganizationEntity org) {
        return new MaintenanceTypeView(e.getId(), e.getVersion(), e.getName(), e.getKind(), e.getDefaultIntervalDays(),
                e.getDefaultIntervalKm(), e.isActive());
    }
}
