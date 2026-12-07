import { Checkbox, Col, Row } from "antd";
import { useSettingsSection, SettingsCard } from "../SettingsForm";
import { DAYS, type CollectionPolicyForm, type Day } from "../api";
import { Field } from "@/components/Field.tsx";
import { PercentInput } from "@/components/inputs.tsx";
import { t } from "@/i18n/t.ts";

type Values = Omit<CollectionPolicyForm, "version">;

/** Settings › Collections and finances › Collections and recovery (desktop CollectionPolicySection). */
export function CollectionPolicySection() {
    const state = useSettingsSection<CollectionPolicyForm, Values>({
        name: "collection-policy",
        section: "COLLECTION_POLICY",
        toValues: ({ version: _version, ...values }) => values,
        toBody: (values, loaded) => ({ ...values, version: loaded.version }),
        fields: ["restDays", "objective", "redThreshold"],
        savedKey: "collectionPolicy.saved",
    });
    const { control } = state.form;
    return (
        <SettingsCard titleKey="settings.collectionPolicy" descriptionKey="collectionPolicy.description"
                      section="COLLECTION_POLICY" state={state}>
            <div className="fms-form-section">{t("collectionPolicy.section.rest")}</div>
            <Field control={control} name="restDays" label={t("collectionPolicy.restDays")} help={t("collectionPolicy.restDays.help")}>
                {(f) => (
                    <Checkbox.Group
                        value={f.value}
                        onChange={(v) => f.onChange(DAYS.filter((d) => (v as Day[]).includes(d)))}
                        options={DAYS.map((d) => ({ value: d, label: t(`day.${d}`) }))}
                    />
                )}
            </Field>
            <div className="fms-form-section">{t("collectionPolicy.section.kpi")}</div>
            <Row gutter={16}>
                <Col xs={24} md={12}>
                    <Field control={control} name="objective" label={t("collectionPolicy.objective")}
                           help={t("collectionPolicy.objective.help")} required>
                        {(f) => <PercentInput id="objective" value={f.value} onChange={f.onChange} />}
                    </Field>
                </Col>
                <Col xs={24} md={12}>
                    <Field control={control} name="redThreshold" label={t("collectionPolicy.red")} help={t("collectionPolicy.red.help")} required>
                        {(f) => <PercentInput id="redThreshold" value={f.value} onChange={f.onChange} />}
                    </Field>
                </Col>
            </Row>
        </SettingsCard>
    );
}
