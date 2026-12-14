package org.gu.fms.server.allocation;

import org.gu.fms.domain.allocation.AllocationRule;
import org.gu.fms.domain.allocation.AllocationRules;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.allocation.api.AllocationRuleRequest;
import org.gu.fms.server.allocation.api.AllocationRuleView;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.platform.crud.CrudContext;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.crud.ReferenceService;
import org.gu.fms.server.platform.crud.TenantRepository;
import org.gu.fms.server.settings.SettingsSection;
import org.gu.fms.server.subscription.FmsFeatures;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Provision rules (Settings › Payroll and provisions), same rules as the desktop AllocationRuleService (unique name,
 * at most 100 % of active provisions on one percentage basis), plus the plan rule of {@link AllocationPlanRules}.
 * Not deletable, as on the desktop: a rule is deactivated.
 */
@Service
@Transactional(readOnly = true)
public class AllocationRuleService
        extends ReferenceService<AllocationRule, AllocationRuleEntity, AllocationRuleRequest, AllocationRuleView> {

    private final AllocationRuleRepository rules;
    private final VehicleRepository vehicles;

    public AllocationRuleService(CrudContext ctx, AllocationRuleRepository rules, VehicleRepository vehicles) {
        super(ctx);
        this.rules = rules;
        this.vehicles = vehicles;
    }

    @Override
    protected String auditType() {
        return "allocation_rule";
    }

    @Override
    protected SettingsSection section() {
        return SettingsSection.PROVISIONS;
    }

    @Override
    protected TenantRepository<AllocationRuleEntity> repository() {
        return rules;
    }

    @Override
    protected List<AllocationRuleEntity> findAll(long organisationId) {
        return rules.findByOrganisationIdOrderByNameAsc(organisationId);
    }

    @Override
    protected AllocationRule toDomain(AllocationRuleRequest r, Long id, long version, CurrencyUnit currency) {
        return new AllocationRule(id, version, r.name(), r.purpose(), r.basis(), Inputs.percent("rate", r.rate()),
                Inputs.money(r.amount(), currency), r.active() == null || r.active(), r.method());
    }

    @Override
    protected AllocationRule normalize(AllocationRule r) {
        return AllocationRules.normalize(r);
    }

    @Override
    protected List<FieldError> validate(AllocationRule r, OrganizationEntity org) {
        return AllocationRules.validate(r);
    }

    @Override
    protected void check(OrganizationEntity org, AllocationRule r, AllocationRule before, List<FieldError> errors) {
        if (r.name() != null) {
            boolean taken = r.id() == null
                    ? rules.existsByOrganisationIdAndNameIgnoreCase(org.getId(), r.name())
                    : rules.existsByOrganisationIdAndNameIgnoreCaseAndIdNot(org.getId(), r.name(), r.id());
            if (taken) {
                errors.add(FieldError.of("name", "allocation.name.taken", r.name()));
            }
        }
        if (r.active() && AllocationPlanRules.COMPUTED_PURPOSES.contains(r.purpose())) {
            errors.add(FieldError.of("purpose", "allocation.purpose.computed"));
        }
        if (r.basis() != null && r.basis().isPercentage() && r.rate() != null) {
            List<AllocationRule> all = findAll(org.getId()).stream().map(e -> e.toDomain(org.currencyUnit())).toList();
            BigDecimal total = AllocationRules.totalForBasis(r, all);
            if (AllocationRules.exceedsHundred(total)) {
                errors.add(FieldError.of("rate", "allocation.totalExceeds", total.stripTrailingZeros().toPlainString()));
            }
        }
    }

    @Override
    protected void authorize(AllocationRule r, AllocationRule before) {
        if (AllocationPlanRules.needsAdvanced(r, before)) {
            ctx.access().requireFeature(FmsFeatures.ADVANCED_PROVISIONS);
        }
    }

    @Override
    protected FieldError uniqueViolation(AllocationRule r, String databaseMessage) {
        return databaseMessage.contains("allocation_rule_name_uq")
                ? FieldError.of("name", "allocation.name.taken", r.name()) : null;
    }

    @Override
    protected AllocationRuleEntity newEntity(long organisationId, Instant now) {
        return new AllocationRuleEntity(organisationId, now);
    }

    @Override
    protected AllocationRuleView view(AllocationRuleEntity e, OrganizationEntity org) {
        AllocationRule r = e.toDomain(org.currencyUnit());
        return new AllocationRuleView(r.id(), r.version(), r.name(), r.purpose(), r.basis(), Inputs.value(r.rate()),
                Inputs.minor(r.amount()), r.active(), r.method(), AllocationPlanRules.isAdvanced(r.basis()),
                e.getVehicleId());
    }

    /**
     * A provision for one vehicle only (Premium {@code vehicle_provisions}, ADR SaaS-013): a vehicle of the
     * organisation; setting or changing it needs the feature, clearing it never does.
     */
    @Override
    protected void applyExtra(AllocationRuleEntity entity, AllocationRuleRequest request, OrganizationEntity org) {
        Long vehicle = request.vehicleId();
        if (java.util.Objects.equals(vehicle, entity.getVehicleId())) {
            return;
        }
        if (vehicle != null) {
            ctx.access().requireFeature(FmsFeatures.VEHICLE_PROVISIONS);
            if (vehicles.findByIdAndOrganisationId(vehicle, org.getId()).isEmpty()) {
                throw ValidationException.of(FieldError.of("vehicleId", "allocation.vehicle.unknown"));
            }
        }
        entity.setVehicleId(vehicle);
    }
}
