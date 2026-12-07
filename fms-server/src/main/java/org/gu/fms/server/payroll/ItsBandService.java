package org.gu.fms.server.payroll;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.payroll.ItsBand;
import org.gu.fms.domain.payroll.ItsBandRules;
import org.gu.fms.domain.payroll.ItsScale;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.payroll.api.ItsBandRequest;
import org.gu.fms.server.payroll.api.ItsBandView;
import org.gu.fms.server.platform.crud.CrudContext;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.crud.ReferenceService;
import org.gu.fms.server.platform.crud.TenantRepository;
import org.gu.fms.server.settings.SettingsSection;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * ITS scale bands, grouped by effective date (Settings › Payroll › ITS). Each change is checked against the whole
 * scale of its date ({@link ItsBandRules}, shared with the desktop); a scale still missing its open band is
 * reported by {@link #incompleteScales()} without blocking the entry.
 */
@Service
@Transactional(readOnly = true)
public class ItsBandService extends ReferenceService<ItsBand, ItsBandEntity, ItsBandRequest, ItsBandView> {

    private final ItsBandRepository bands;

    public ItsBandService(CrudContext ctx, ItsBandRepository bands) {
        super(ctx);
        this.bands = bands;
    }

    /** Effective dates whose scale is incomplete or inconsistent (empty = every scale is usable). */
    public List<LocalDate> incompleteScales() {
        OrganizationEntity org = ctx.organisations().current();
        CurrencyUnit currency = org.currencyUnit();
        Map<LocalDate, List<ItsBand>> byDate = findAll(org.getId()).stream()
                .map(e -> e.toDomain(currency))
                .collect(Collectors.groupingBy(ItsBand::effectiveFrom, TreeMap::new, Collectors.toList()));
        return byDate.entrySet().stream()
                .filter(e -> !ItsScale.validate(e.getValue()).isEmpty())
                .map(Map.Entry::getKey)
                .toList();
    }

    @Override
    protected String auditType() {
        return "its_band";
    }

    @Override
    protected SettingsSection section() {
        return SettingsSection.PAYROLL;
    }

    @Override
    protected TenantRepository<ItsBandEntity> repository() {
        return bands;
    }

    /** Newest scale first; inside a scale, increasing limits and the open band (no limit) last. */
    @Override
    protected List<ItsBandEntity> findAll(long organisationId) {
        return bands.findByOrganisationId(organisationId).stream()
                .sorted(Comparator.comparing(ItsBandEntity::getEffectiveFrom, Comparator.reverseOrder())
                        .thenComparing(ItsBandEntity::getUpTo, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    @Override
    protected ItsBand toDomain(ItsBandRequest r, Long id, long version, CurrencyUnit currency) {
        return new ItsBand(id, version, r.effectiveFrom(), Inputs.money(r.upTo(), currency),
                Inputs.percent("rate", r.rate()), Inputs.money(r.fixedAmount(), currency));
    }

    @Override
    protected ItsBand normalize(ItsBand b) {
        return b;
    }

    @Override
    protected List<FieldError> validate(ItsBand b, OrganizationEntity org) {
        return ItsBandRules.validate(b);
    }

    @Override
    protected void check(OrganizationEntity org, ItsBand b, ItsBand before, List<FieldError> errors) {
        if (b.effectiveFrom() == null) {
            return;
        }
        CurrencyUnit currency = org.currencyUnit();
        List<ItsBand> sameDate = bands.findByOrganisationIdAndEffectiveFrom(org.getId(), b.effectiveFrom()).stream()
                .map(e -> e.toDomain(currency)).toList();
        errors.addAll(ItsBandRules.checkInScale(b, sameDate));
    }

    @Override
    protected FieldError uniqueViolation(ItsBand b, String databaseMessage) {
        return databaseMessage.contains("its_band_limit_uq") ? FieldError.of("upTo", "its.band.duplicate") : null;
    }

    @Override
    protected ItsBandEntity newEntity(long organisationId, Instant now) {
        return new ItsBandEntity(organisationId, now);
    }

    @Override
    protected ItsBandView view(ItsBandEntity e, OrganizationEntity org) {
        ItsBand b = e.toDomain(org.currencyUnit());
        return new ItsBandView(b.id(), b.version(), b.effectiveFrom(), Inputs.minor(b.upTo()), Inputs.value(b.rate()),
                Inputs.minor(b.fixedAmount()));
    }
}
