import { InputNumber, Space, Typography } from "antd";
import { useSettingsSection, SettingsCard } from "../settings/SettingsForm";
import type { PlanningAssumptionsForm } from "../settings/api";
import { Field } from "@/components/Field";
import { t } from "@/i18n/t";

type Values = Omit<PlanningAssumptionsForm, "version">;
const FIELDS = ["prudentCollections", "prudentCosts", "baseCollections", "baseCosts", "optimisticCollections",
    "optimisticCosts"] as const;

function Percent({ id, value, onChange }: { id: string; value: number | null; onChange: (v: number | null) => void }) {
    return (
        <InputNumber<number> id={id} value={value ?? null} min={0} max={300} step={5} decimalSeparator="," suffix="%"
                             style={{ width: 130 }}
                             onChange={(v) => onChange(v === null || v === undefined ? null : Math.round(v * 100) / 100)} />
    );
}

/**
 * The owner's assumptions of the three scenarios (ADR SaaS-013): share of the expected collections and of the usual
 * costs each one keeps. Salaries and instalments are contractual and are not scaled.
 */
export function AssumptionsSection({ onSaved }: { onSaved?: () => void }) {
    const state = useSettingsSection<PlanningAssumptionsForm, Values>({
        name: "planning",
        section: "PLANNING",
        toValues: ({ version: _v, ...values }) => values,
        toBody: (values, loaded) => ({ version: loaded.version, ...values }),
        fields: [...FIELDS],
        savedKey: "planning.assumptions.saved",
        onSaved,
    });
    const c = state.form.control;
    return (
        <SettingsCard titleKey="planning.assumptions.title" descriptionKey="planning.assumptions.description"
                      section="PLANNING" state={state}>
            {(["prudent", "base", "optimistic"] as const).map((s) => (
                <div key={s} className="fms-planning-assumption">
                    <Typography.Text strong className="fms-planning-assumption-name">
                        {t(`planning.scenario.${s.toUpperCase()}`)}
                    </Typography.Text>
                    <Space size={16} wrap>
                        <Field control={c} name={`${s}Collections`} label={t("planning.assumptions.collections")}>
                            {(f) => <Percent id={f.name} value={f.value} onChange={f.onChange} />}
                        </Field>
                        <Field control={c} name={`${s}Costs`} label={t("planning.assumptions.costs")}>
                            {(f) => <Percent id={f.name} value={f.value} onChange={f.onChange} />}
                        </Field>
                    </Space>
                </div>
            ))}
        </SettingsCard>
    );
}
