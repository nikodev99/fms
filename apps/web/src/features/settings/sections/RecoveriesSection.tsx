import { Checkbox, Col, Row } from "antd";
import { useSettingsSection, SettingsCard } from "../SettingsForm";
import type { RecoveryPolicyForm } from "../api";
import { Field } from "@/components/Field.tsx";
import { PercentInput } from "@/components/inputs.tsx";
import { t } from "@/i18n/t.ts";

type Values = Omit<RecoveryPolicyForm, "version">;

/** Settings › Payroll › Recoveries proposed on draft payslips (desktop RecoverySection). */
export function RecoveriesSection() {
    const state = useSettingsSection<RecoveryPolicyForm, Values>({
        name: "recoveries",
        section: "PAYROLL",
        toValues: ({ version: _version, ...values }) => values,
        toBody: (values, loaded) => ({ ...values, version: loaded.version }),
        fields: ["recoverAdvances", "recoverShortages", "recoverOtherDebts", "debtCap"],
        savedKey: "recoveries.saved",
    });
    const { control } = state.form;
    const check = (name: "recoverAdvances" | "recoverShortages" | "recoverOtherDebts", label: string, help?: string) => (
        <Field control={control} name={name} help={help}>
            {(f) => <Checkbox checked={f.value} onChange={(e) => f.onChange(e.target.checked)}>{label}</Checkbox>}
        </Field>
    );
    return (
        <SettingsCard titleKey="settings.recoveries" descriptionKey="recoveries.description" section="PAYROLL" state={state}>
            {check("recoverAdvances", t("recoveries.advances"), t("recoveries.advances.help"))}
            {check("recoverShortages", t("recoveries.shortages"))}
            {check("recoverOtherDebts", t("recoveries.other"))}
            <Row gutter={16}>
                <Col xs={24} md={12}>
                    <Field control={control} name="debtCap" label={t("recoveries.cap")} help={t("recoveries.cap.help")} required>
                        {(f) => <PercentInput id="debtCap" value={f.value} onChange={f.onChange} />}
                    </Field>
                </Col>
            </Row>
        </SettingsCard>
    );
}
