package org.gu.fms.server.settings;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.fund.DistributionMode;
import org.gu.fms.server.fund.FundService;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.settings.api.FundPolicyForm;
import org.gu.fms.server.subscription.FmsFeatures;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Settings › Provisions › Envelopes (owner, Standard):
 * <ul>
 *   <li>whether the collections fund the loans through the Emprunts GL (ADR SaaS-013). On by default. Off: some owners
 *       take a loan for the business and repay it from elsewhere; the GL is then switched off (no due, no share, no
 *       alert) and the instalments are paid by the owner's;</li>
 *   <li>how the collections are shared out among the envelopes (ADR SaaS-014): each envelope its day's due, the rest to
 *       the owner (default); the late caught up after the day's dues; or the priority model of 12/12/2026.</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class FundPolicyService extends SettingsFormService<FundPolicyService.FundPolicy, FundPolicyForm> {

    static final String LOANS_FUNDED = "funds.loansFunded";
    static final String DISTRIBUTION = "funds.distribution";

    /** The two choices of the form. */
    public record FundPolicy(boolean loansFunded, DistributionMode distribution) {
    }

    private final ObjectProvider<FundService> funds;

    public FundPolicyService(SettingsStore store, OrganizationService organisations, SettingsAccess access,
                             ObjectProvider<FundService> funds) {
        super(store, organisations, access);
        this.funds = funds;
    }

    /** Whether the loans are funded by the collections (true unless the owner switched it off). */
    public boolean loansFunded(long organisationId) {
        return policy(organisationId).loansFunded();
    }

    /** How the collections are shared out (DAY_DUES unless the owner chose another mode). */
    public DistributionMode distribution(long organisationId) {
        return policy(organisationId).distribution();
    }

    private FundPolicy policy(long organisationId) {
        return parse(store.read(organisationId, keys()));
    }

    private static FundPolicy parse(SettingsStore.Snapshot stored) {
        DistributionMode mode = DistributionMode.DAY_DUES;
        String text = stored.get(DISTRIBUTION);
        if (text != null) {
            try {
                mode = DistributionMode.valueOf(text);
            } catch (IllegalArgumentException e) {
                mode = DistributionMode.DAY_DUES;
            }
        }
        return new FundPolicy(SettingsStore.bool(stored.get(LOANS_FUNDED), true), mode);
    }

    @Override
    protected String name() {
        return "funds";
    }

    @Override
    protected SettingsSection section() {
        return SettingsSection.FUNDS;
    }

    @Override
    protected List<String> keys() {
        return List.of(LOANS_FUNDED, DISTRIBUTION);
    }

    @Override
    protected FundPolicy read(SettingsStore.Snapshot stored, OrganizationEntity org) {
        return parse(stored);
    }

    @Override
    protected Map<String, String> write(FundPolicy value) {
        return Map.of(LOANS_FUNDED, Boolean.toString(value.loansFunded()), DISTRIBUTION, value.distribution().name());
    }

    @Override
    protected FundPolicy fromForm(FundPolicyForm f, OrganizationEntity org) {
        List<FieldError> errors = new ArrayList<>();
        if (f.loansFunded() == null) {
            errors.add(FieldError.of("loansFunded", "validation.required"));
        }
        if (f.distribution() == null) {
            errors.add(FieldError.of("distribution", "validation.required"));
        }
        ValidationException.throwIfAny(errors);
        return new FundPolicy(Boolean.TRUE.equals(f.loansFunded()), f.distribution());
    }

    @Override
    protected FundPolicyForm toForm(FundPolicy value, long version, OrganizationEntity org) {
        return new FundPolicyForm(version, value.loansFunded(), value.distribution());
    }

    @Override
    protected void authorize(FundPolicy value, FundPolicy before) {
        access.requireFeature(FmsFeatures.FUND_ACCOUNTING);
    }

    /**
     * The Emprunts GL follows at once: switched off (or on again) in the same transaction. A new distribution mode
     * applies from the next validation of a day; what is already shared out stays as it is.
     */
    @Override
    protected void afterWrite(FundPolicy value, FundPolicy before, OrganizationEntity org) {
        funds.ifAvailable(f -> f.sync(org));
    }
}