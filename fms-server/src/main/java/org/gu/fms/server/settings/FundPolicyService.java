package org.gu.fms.server.settings;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.server.fund.FundService;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.settings.api.FundPolicyForm;
import org.gu.fms.server.subscription.FmsFeatures;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Settings › Provisions › Loans (owner, ADR SaaS-013): whether the collections fund the loans through the Emprunts GL.
 * On by default. Off: some owners take a loan for the business and repay it from elsewhere; the GL is then switched
 * off (no due, no share, no alert) and the instalments are paid by the owner's.
 */
@Service
@Transactional(readOnly = true)
public class FundPolicyService extends SettingsFormService<Boolean, FundPolicyForm> {

    static final String LOANS_FUNDED = "funds.loansFunded";

    private final ObjectProvider<FundService> funds;

    public FundPolicyService(SettingsStore store, OrganizationService organisations, SettingsAccess access,
                             ObjectProvider<FundService> funds) {
        super(store, organisations, access);
        this.funds = funds;
    }

    /** Whether the loans are funded by the collections (true unless the owner switched it off). */
    public boolean loansFunded(long organisationId) {
        return SettingsStore.bool(store.read(organisationId, keys()).get(LOANS_FUNDED), true);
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
        return List.of(LOANS_FUNDED);
    }

    @Override
    protected Boolean read(SettingsStore.Snapshot stored, OrganizationEntity org) {
        return SettingsStore.bool(stored.get(LOANS_FUNDED), true);
    }

    @Override
    protected Map<String, String> write(Boolean value) {
        return Map.of(LOANS_FUNDED, Boolean.toString(value));
    }

    @Override
    protected Boolean fromForm(FundPolicyForm f, OrganizationEntity org) {
        if (f.loansFunded() == null) {
            throw ValidationException.of(FieldError.of("loansFunded", "validation.required"));
        }
        return f.loansFunded();
    }

    @Override
    protected FundPolicyForm toForm(Boolean value, long version, OrganizationEntity org) {
        return new FundPolicyForm(version, value);
    }

    @Override
    protected void authorize(Boolean value, Boolean before) {
        access.requireFeature(FmsFeatures.FUND_ACCOUNTING);
    }

    /** The Emprunts GL follows at once: switched off (or on again) in the same transaction. */
    @Override
    protected void afterWrite(Boolean value, Boolean before, OrganizationEntity org) {
        funds.ifAvailable(f -> f.sync(org));
    }
}
