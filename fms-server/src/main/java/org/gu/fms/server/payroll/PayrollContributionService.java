package org.gu.fms.server.payroll;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.payroll.PayrollContribution;
import org.gu.fms.domain.payroll.PayrollContributionRules;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.payroll.api.PayrollContributionRequest;
import org.gu.fms.server.payroll.api.PayrollContributionView;
import org.gu.fms.server.platform.crud.CrudContext;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.crud.ReferenceService;
import org.gu.fms.server.platform.crud.TenantRepository;
import org.gu.fms.server.settings.SettingsSection;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Payroll contributions and taxes (Settings › Payroll), same rules as the desktop PayrollContributionService: the
 * code is frozen after creation (payroll refers to it); a new rate is a new dated row. Rows are never deleted: they
 * prove the rates applied to past payslips.
 */
@Service
@Transactional(readOnly = true)
public class PayrollContributionService extends ReferenceService<PayrollContribution, PayrollContributionEntity,
        PayrollContributionRequest, PayrollContributionView> {

    private final PayrollContributionRepository contributions;

    public PayrollContributionService(CrudContext ctx, PayrollContributionRepository contributions) {
        super(ctx);
        this.contributions = contributions;
    }

    @Override
    protected String auditType() {
        return "payroll_contribution";
    }

    @Override
    protected SettingsSection section() {
        return SettingsSection.PAYROLL;
    }

    @Override
    protected TenantRepository<PayrollContributionEntity> repository() {
        return contributions;
    }

    @Override
    protected List<PayrollContributionEntity> findAll(long organisationId) {
        return contributions.findByOrganisationIdOrderByCodeAscEffectiveFromDesc(organisationId);
    }

    @Override
    protected PayrollContribution toDomain(PayrollContributionRequest r, Long id, long version, CurrencyUnit currency) {
        return new PayrollContribution(id, version, r.code(), r.name(), r.group(), r.payer(),
                Inputs.percent("rate", r.rate()), Inputs.money(r.monthlyCeiling(), currency),
                Inputs.money(r.monthlyFloor(), currency), r.enabled() == null || r.enabled(), r.effectiveFrom(),
                r.legalSource(), Boolean.TRUE.equals(r.verified()));
    }

    @Override
    protected PayrollContribution normalize(PayrollContribution c) {
        return PayrollContributionRules.normalize(c);
    }

    @Override
    protected List<FieldError> validate(PayrollContribution c, OrganizationEntity org) {
        return PayrollContributionRules.validate(c);
    }

    @Override
    protected void check(OrganizationEntity org, PayrollContribution c, PayrollContribution before,
                         List<FieldError> errors) {
        if (before != null && !Objects.equals(before.code(), c.code())) {
            errors.add(FieldError.of("code", "contribution.code.fixed"));
        }
        if (c.code() != null && c.effectiveFrom() != null) {
            boolean exists = c.id() == null
                    ? contributions.existsByOrganisationIdAndCodeAndEffectiveFrom(org.getId(), c.code(), c.effectiveFrom())
                    : contributions.existsByOrganisationIdAndCodeAndEffectiveFromAndIdNot(org.getId(), c.code(),
                    c.effectiveFrom(), c.id());
            if (exists) {
                errors.add(FieldError.of("effectiveFrom", "contribution.versionExists"));
            }
        }
    }

    @Override
    protected FieldError uniqueViolation(PayrollContribution c, String databaseMessage) {
        return databaseMessage.contains("payroll_contribution_version_uq")
                ? FieldError.of("effectiveFrom", "contribution.versionExists") : null;
    }

    @Override
    protected PayrollContributionEntity newEntity(long organisationId, Instant now) {
        return new PayrollContributionEntity(organisationId, now);
    }

    @Override
    protected PayrollContributionView view(PayrollContributionEntity e, OrganizationEntity org) {
        PayrollContribution c = e.toDomain(org.currencyUnit());
        return new PayrollContributionView(c.id(), c.version(), c.code(), c.name(), c.group(), c.payer(),
                Inputs.value(c.rate()), Inputs.minor(c.monthlyCeiling()), Inputs.minor(c.monthlyFloor()), c.enabled(),
                c.effectiveFrom(), c.legalSource(), c.verified());
    }
}
