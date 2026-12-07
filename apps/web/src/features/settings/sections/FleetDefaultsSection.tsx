import { Col, Row } from "antd";
import { useSettingsSection, SettingsCard } from "../SettingsForm";
import { PlanLock, useFeature } from "../access";
import type { FleetPreferencesForm } from "../api";
import { Field } from "@/components/Field.tsx";
import { IntegerInput, MoneyInput, PercentInput } from "@/components/inputs.tsx";
import { t } from "@/i18n/t.ts";

type Values = Omit<FleetPreferencesForm, "version">;
const FIELDS = ["defaultRepairThreshold", "repairWarningPercent", "documentAlertDays", "maintenanceAlertDays",
    "maintenanceAlertKm", "loanAlertDays"] as const;

/**
 * Settings › Fleet › Thresholds and alerts (desktop FleetDefaultsSection). The two repair-threshold fields belong to
 * the repair_threshold feature (Standard): shown, locked, and kept unchanged when the plan does not include it.
 */
export function FleetDefaultsSection() {
    const threshold = useFeature("repair_threshold");
    const state = useSettingsSection<FleetPreferencesForm, Values>({
        name: "fleet",
        section: "FLEET",
        toValues: ({ version: _version, ...values }) => values,
        toBody: (values, loaded) => ({ ...values, version: loaded.version }),
        fields: FIELDS,
        savedKey: "fleetDefaults.saved",
    });
    const { control } = state.form;
    const lockThreshold = !threshold.entitled;

    return (
        <SettingsCard titleKey="settings.fleetDefaults" descriptionKey="fleetDefaults.description" section="FLEET" state={state}>
            <div className="fms-form-section">{t("fleetDefaults.section.repairs")}</div>
            <Row gutter={16}>
                <Col xs={24} md={12}>
                    <Field control={control} name="defaultRepairThreshold" label={t("fleetDefaults.threshold")}
                           help={t("fleetDefaults.threshold.help")} extra={<PlanLock feature="repair_threshold" />}>
                        {(f) => <MoneyInput id="defaultRepairThreshold" value={f.value} onChange={f.onChange} disabled={lockThreshold} />}
                    </Field>
                </Col>
                <Col xs={24} md={12}>
                    <Field control={control} name="repairWarningPercent" label={t("fleetDefaults.warning")}
                           help={t("fleetDefaults.warning.help")} extra={<PlanLock feature="repair_threshold" />}>
                        {(f) => <PercentInput id="repairWarningPercent" value={f.value} onChange={f.onChange} disabled={lockThreshold} />}
                    </Field>
                </Col>
            </Row>
            <div className="fms-form-section">{t("fleetDefaults.section.alerts")}</div>
            <Row gutter={16}>
                <Col xs={24} md={12}>
                    <Field control={control} name="documentAlertDays" label={t("fleetDefaults.docDays")}
                           help={t("fleetDefaults.docDays.help")} required>
                        {(f) => <IntegerInput id="documentAlertDays" value={f.value} onChange={f.onChange} unit={t("unit.daysBefore")} />}
                    </Field>
                </Col>
                <Col xs={24} md={12}>
                    <Field control={control} name="loanAlertDays" label={t("fleetDefaults.loanDays")} required>
                        {(f) => <IntegerInput id="loanAlertDays" value={f.value} onChange={f.onChange} unit={t("unit.daysBefore")} />}
                    </Field>
                </Col>
                <Col xs={24} md={12}>
                    <Field control={control} name="maintenanceAlertDays" label={t("fleetDefaults.maintDays")} required>
                        {(f) => <IntegerInput id="maintenanceAlertDays" value={f.value} onChange={f.onChange} unit={t("unit.daysBefore")} />}
                    </Field>
                </Col>
                <Col xs={24} md={12}>
                    <Field control={control} name="maintenanceAlertKm" label={t("fleetDefaults.maintKm")}
                           help={t("fleetDefaults.maint.help")} required>
                        {(f) => <IntegerInput id="maintenanceAlertKm" value={f.value} onChange={f.onChange} unit={t("unit.km")} />}
                    </Field>
                </Col>
            </Row>
        </SettingsCard>
    );
}
