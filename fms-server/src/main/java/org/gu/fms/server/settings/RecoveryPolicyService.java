package org.gu.fms.server.settings;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.Percent;
import org.gu.fms.domain.payroll.RecoveryPolicy;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.settings.api.RecoveryPolicyForm;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Settings › Payroll › Recoveries proposed on draft payslips (desktop RecoveryPolicyService, same keys). */
@Service
@Transactional(readOnly = true)
public class RecoveryPolicyService extends SettingsFormService<RecoveryPolicy, RecoveryPolicyForm> {

    static final String ADVANCES = "payroll.recoverAdvances";
    static final String SHORTAGES = "payroll.recoverShortages";
    static final String OTHER = "payroll.recoverOtherDebts";
    static final String CAP = "payroll.debtCapBp";

    public RecoveryPolicyService(SettingsStore store, OrganizationService organisations, SettingsAccess access) {
        super(store, organisations, access);
    }

    @Override
    protected String name() {
        return "recoveries";
    }

    @Override
    protected SettingsSection section() {
        return SettingsSection.PAYROLL;
    }

    @Override
    protected List<String> keys() {
        return List.of(ADVANCES, SHORTAGES, OTHER, CAP);
    }

    @Override
    protected RecoveryPolicy read(SettingsStore.Snapshot s, OrganizationEntity org) {
        return new RecoveryPolicy(SettingsStore.bool(s.get(ADVANCES), true), SettingsStore.bool(s.get(SHORTAGES), true),
                SettingsStore.bool(s.get(OTHER), true), SettingsStore.percent(s.get(CAP), Percent.HUNDRED));
    }

    @Override
    protected Map<String, String> write(RecoveryPolicy p) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put(ADVANCES, Boolean.toString(p.recoverAdvances()));
        values.put(SHORTAGES, Boolean.toString(p.recoverShortages()));
        values.put(OTHER, Boolean.toString(p.recoverOtherDebts()));
        values.put(CAP, SettingsStore.text(p.debtCap()));
        return values;
    }

    @Override
    protected RecoveryPolicy fromForm(RecoveryPolicyForm f, OrganizationEntity org) {
        return new RecoveryPolicy(Boolean.TRUE.equals(f.recoverAdvances()), Boolean.TRUE.equals(f.recoverShortages()),
                Boolean.TRUE.equals(f.recoverOtherDebts()), Inputs.percent("debtCap", f.debtCap()));
    }

    @Override
    protected RecoveryPolicyForm toForm(RecoveryPolicy p, long version, OrganizationEntity org) {
        return new RecoveryPolicyForm(version, p.recoverAdvances(), p.recoverShortages(), p.recoverOtherDebts(),
                Inputs.value(p.debtCap()));
    }

    /** Same refusal as the desktop service: the cap is required. */
    @Override
    protected List<FieldError> validate(RecoveryPolicy p, RecoveryPolicy before, OrganizationEntity org) {
        return p.debtCap() == null ? List.of(FieldError.of("debtCap", "validation.required")) : List.of();
    }
}
