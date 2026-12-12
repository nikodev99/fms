package org.gu.fms.server.fund;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.fund.CompanyTax;
import org.gu.fms.domain.fund.CompanyTaxRules;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.fund.api.CompanyTaxRequest;
import org.gu.fms.server.fund.api.CompanyTaxView;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.platform.crud.CrudContext;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.crud.ReferenceService;
import org.gu.fms.server.platform.crud.TenantRepository;
import org.gu.fms.server.settings.SettingsSection;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Settings › Payroll and provisions › Company taxes (ADR SaaS-010): the amounts the owner pays for his company (the
 * Taxes envelope takes its share of each day). Every plan: Basic shows what to set aside for them. Deletable while
 * unused (deactivate otherwise; nothing references them, the dues keep their name).
 */
@Service
@Transactional(readOnly = true)
public class CompanyTaxService extends ReferenceService<CompanyTax, CompanyTaxEntity, CompanyTaxRequest, CompanyTaxView> {

    private final CompanyTaxRepository taxes;

    public CompanyTaxService(CrudContext ctx, CompanyTaxRepository taxes) {
        super(ctx);
        this.taxes = taxes;
    }

    @Override
    protected String auditType() {
        return "company_tax";
    }

    @Override
    protected SettingsSection section() {
        return SettingsSection.PAYROLL;
    }

    @Override
    protected TenantRepository<CompanyTaxEntity> repository() {
        return taxes;
    }

    @Override
    protected List<CompanyTaxEntity> findAll(long organisationId) {
        return taxes.findByOrganisationIdOrderByNameAsc(organisationId);
    }

    @Override
    protected CompanyTax toDomain(CompanyTaxRequest r, Long id, long version, CurrencyUnit currency) {
        return new CompanyTax(id, version, r.name(), Inputs.money(r.amount(), currency), r.periodicity(),
                r.active() == null || r.active(), r.notes());
    }

    @Override
    protected CompanyTax normalize(CompanyTax t) {
        return CompanyTaxRules.normalize(t);
    }

    @Override
    protected List<FieldError> validate(CompanyTax t, OrganizationEntity org) {
        return CompanyTaxRules.validate(t);
    }

    @Override
    protected void check(OrganizationEntity org, CompanyTax t, CompanyTax before, List<FieldError> errors) {
        if (t.name() != null) {
            boolean taken = t.id() == null ? taxes.existsByOrganisationIdAndNameIgnoreCase(org.getId(), t.name())
                    : taxes.existsByOrganisationIdAndNameIgnoreCaseAndIdNot(org.getId(), t.name(), t.id());
            if (taken) {
                errors.add(FieldError.of("name", "companyTax.name.taken", t.name()));
            }
        }
    }

    @Override
    protected FieldError uniqueViolation(CompanyTax t, String databaseMessage) {
        return databaseMessage.contains("company_tax_name_uq") ? FieldError.of("name", "companyTax.name.taken", t.name())
                : null;
    }

    @Override
    protected CompanyTaxEntity newEntity(long organisationId, Instant now) {
        return new CompanyTaxEntity(organisationId, now);
    }

    @Override
    protected CompanyTaxView view(CompanyTaxEntity e, OrganizationEntity org) {
        CompanyTax t = e.toDomain(org.currencyUnit());
        return new CompanyTaxView(t.id(), t.version(), t.name(), t.amount().minor(), t.periodicity(), t.active(),
                t.notes());
    }

    /** Active taxes, for the Taxes envelope. */
    public List<CompanyTax> active(OrganizationEntity org) {
        return taxes.findByOrganisationIdOrderByNameAsc(org.getId()).stream()
                .map(e -> e.toDomain(org.currencyUnit())).filter(CompanyTax::active).toList();
    }
}
