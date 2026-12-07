package org.gu.fms.server.settings;

import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.payroll.ItsSettings;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.settings.api.ItsSettingsForm;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Settings › Payroll › ITS outside the scale (desktop ItsSettingsService). No fallback for the abatement and the
 * minimum tax: absent = not configured, nothing invented. The scale itself: {@code ItsBandService}.
 */
@Service
@Transactional(readOnly = true)
public class ItsSettingsService extends SettingsFormService<ItsSettings, ItsSettingsForm> {

    static final String ENABLED = "its.enabled";
    static final String ABATEMENT = "its.abatementBp";
    static final String MINIMUM = "its.minimumTax";
    static final String SOURCE = "its.legalSource";

    public ItsSettingsService(SettingsStore store, OrganizationService organisations, SettingsAccess access) {
        super(store, organisations, access);
    }

    @Override
    protected String name() {
        return "its";
    }

    @Override
    protected SettingsSection section() {
        return SettingsSection.PAYROLL;
    }

    @Override
    protected List<String> keys() {
        return List.of(ENABLED, ABATEMENT, MINIMUM, SOURCE);
    }

    @Override
    protected ItsSettings read(SettingsStore.Snapshot s, OrganizationEntity org) {
        return new ItsSettings(SettingsStore.bool(s.get(ENABLED), false), SettingsStore.percent(s.get(ABATEMENT), null),
                SettingsStore.money(s.get(MINIMUM), org.currencyUnit()), s.get(SOURCE));
    }

    @Override
    protected Map<String, String> write(ItsSettings its) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put(ENABLED, Boolean.toString(its.enabled()));
        values.put(ABATEMENT, SettingsStore.text(its.abatement()));
        values.put(MINIMUM, SettingsStore.text(its.minimumTax()));
        values.put(SOURCE, TextRules.normalize(its.legalSource()));
        return values;
    }

    @Override
    protected ItsSettings fromForm(ItsSettingsForm f, OrganizationEntity org) {
        return new ItsSettings(Boolean.TRUE.equals(f.enabled()), Inputs.percent("abatement", f.abatement()),
                Inputs.money(f.minimumTax(), org.currencyUnit()), f.legalSource());
    }

    @Override
    protected ItsSettingsForm toForm(ItsSettings its, long version, OrganizationEntity org) {
        return new ItsSettingsForm(version, its.enabled(), Inputs.value(its.abatement()), Inputs.minor(its.minimumTax()),
                its.legalSource());
    }

    @Override
    protected List<FieldError> validate(ItsSettings its, ItsSettings before, OrganizationEntity org) {
        return its.validate();
    }
}