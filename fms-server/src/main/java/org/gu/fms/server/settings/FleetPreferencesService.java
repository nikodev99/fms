package org.gu.fms.server.settings;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.Percent;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.fleet.FleetPreferences;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.settings.api.FleetPreferencesForm;
import org.gu.fms.server.subscription.FmsFeatures;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Settings › Fleet › Thresholds and alerts (desktop FleetPreferencesService, same keys and defaults).
 * The default repair threshold and the "close to threshold" percentage belong to the {@code repair_threshold}
 * feature (Standard): a plan without it keeps the stored values but cannot change them.
 */
@Service
@Transactional(readOnly = true)
public class FleetPreferencesService extends SettingsFormService<FleetPreferences, FleetPreferencesForm> {

    static final String REPAIR_THRESHOLD = "fleet.defaultRepairThreshold";
    static final String WARNING = "fleet.repairWarningBp";
    static final String DOC_DAYS = "fleet.documentAlertDays";
    static final String MAINT_DAYS = "fleet.maintenanceAlertDays";
    static final String MAINT_KM = "fleet.maintenanceAlertKm";
    static final String LOAN_DAYS = "loan.alertDays";

    public FleetPreferencesService(SettingsStore store, OrganizationService organisations, SettingsAccess access) {
        super(store, organisations, access);
    }

    @Override
    protected String name() {
        return "fleet";
    }

    @Override
    protected SettingsSection section() {
        return SettingsSection.FLEET;
    }

    @Override
    protected List<String> keys() {
        return List.of(REPAIR_THRESHOLD, WARNING, DOC_DAYS, MAINT_DAYS, MAINT_KM, LOAN_DAYS);
    }

    @Override
    protected FleetPreferences read(SettingsStore.Snapshot s, OrganizationEntity org) {
        return new FleetPreferences(
                SettingsStore.money(s.get(REPAIR_THRESHOLD), org.currencyUnit()),
                SettingsStore.percent(s.get(WARNING), Percent.of("80")),
                SettingsStore.longValue(s.get(DOC_DAYS), 30),
                SettingsStore.longValue(s.get(MAINT_DAYS), 15),
                SettingsStore.longValue(s.get(MAINT_KM), 500),
                SettingsStore.longValue(s.get(LOAN_DAYS), 7));
    }

    @Override
    protected Map<String, String> write(FleetPreferences p) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put(REPAIR_THRESHOLD, SettingsStore.text(p.defaultRepairThreshold()));
        values.put(WARNING, SettingsStore.text(p.repairWarningPercent()));
        values.put(DOC_DAYS, Long.toString(p.documentAlertDays()));
        values.put(MAINT_DAYS, Long.toString(p.maintenanceAlertDays()));
        values.put(MAINT_KM, Long.toString(p.maintenanceAlertKm()));
        values.put(LOAN_DAYS, Long.toString(p.loanAlertDays()));
        return values;
    }

    @Override
    protected FleetPreferences fromForm(FleetPreferencesForm f, OrganizationEntity org) {
        List<FieldError> missing = new ArrayList<>();
        long doc = required(missing, "documentAlertDays", f.documentAlertDays());
        long maintDays = required(missing, "maintenanceAlertDays", f.maintenanceAlertDays());
        long maintKm = required(missing, "maintenanceAlertKm", f.maintenanceAlertKm());
        long loan = required(missing, "loanAlertDays", f.loanAlertDays());
        ValidationException.throwIfAny(missing);
        return new FleetPreferences(Inputs.money(f.defaultRepairThreshold(), org.currencyUnit()),
                Inputs.percent("repairWarningPercent", f.repairWarningPercent()), doc, maintDays, maintKm, loan);
    }

    @Override
    protected FleetPreferencesForm toForm(FleetPreferences p, long version, OrganizationEntity org) {
        return new FleetPreferencesForm(version, Inputs.minor(p.defaultRepairThreshold()),
                Inputs.value(p.repairWarningPercent()), p.documentAlertDays(), p.maintenanceAlertDays(),
                p.maintenanceAlertKm(), p.loanAlertDays());
    }

    @Override
    protected List<FieldError> validate(FleetPreferences p, FleetPreferences before, OrganizationEntity org) {
        return p.validate();
    }

    @Override
    protected void authorize(FleetPreferences p, FleetPreferences before) {
        boolean thresholdChanged = !Objects.equals(p.defaultRepairThreshold(), before.defaultRepairThreshold())
                || !Objects.equals(p.repairWarningPercent(), before.repairWarningPercent());
        if (thresholdChanged) {
            access.requireFeature(FmsFeatures.REPAIR_THRESHOLD);
        }
    }

    private static long required(List<FieldError> errors, String field, Long value) {
        if (value == null) {
            errors.add(FieldError.of(field, "validation.required"));
            return 0;
        }
        return value;
    }
}
