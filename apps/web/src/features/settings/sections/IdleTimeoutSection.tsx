import { useEffect } from "react";
import { Col, Row, Slider } from "antd";
import { useSettingsSection, SettingsCard } from "../SettingsForm";
import type { SecurityPolicyForm } from "../api";
import { Field } from "@/components/Field.tsx";
import { IntegerInput } from "@/components/inputs.tsx";
import { getSession, updateMe } from "@/lib/session.ts";
import { t } from "@/i18n/t.ts";

type Values = { idleTimeoutMinutes: number | null };

const MARKS = { 5: "5", 15: "15", 30: "30", 45: "45", 60: "60" };

/**
 * Settings › Security › Automatic sign-out: minutes without activity before every member of the organisation is
 * signed out (5 to 60, 30 by default). Only the owner changes it; the others see the value in force.
 */
export function IdleTimeoutSection() {
    const state = useSettingsSection<SecurityPolicyForm, Values>({
        name: "security",
        section: "SECURITY",
        toValues: (form) => ({ idleTimeoutMinutes: form.idleTimeoutMinutes }),
        toBody: (values, loaded) => ({ version: loaded.version, idleTimeoutMinutes: values.idleTimeoutMinutes }),
        fields: ["idleTimeoutMinutes"],
        savedKey: "security.idleTimeout.saved",
    });
    const min = state.loaded?.minMinutes ?? 5;
    const max = state.loaded?.maxMinutes ?? 60;

    // The delay in force for this tab comes with /api/me: align it as soon as the saved value is known.
    useEffect(() => {
        const me = getSession().me;
        const saved = state.loaded?.idleTimeoutMinutes;
        if (me && saved !== undefined && me.idleTimeoutMinutes !== saved) {
            updateMe({ ...me, idleTimeoutMinutes: saved });
        }
    }, [state.loaded?.idleTimeoutMinutes]);

    return (
        <SettingsCard titleKey="security.idleTimeout.title" descriptionKey="security.idleTimeout.description"
                      section="SECURITY" state={state}>
            <Field control={state.form.control} name="idleTimeoutMinutes" label={t("security.idleTimeout.label")}
                   help={t("security.idleTimeout.help", min, max)} required>
                {(f) => (
                    <Row gutter={16} align="middle">
                        <Col flex="auto">
                            <Slider min={min} max={max} step={5} marks={MARKS} value={f.value ?? undefined}
                                    onChange={(v) => f.onChange(v)} tooltip={{ formatter: (v) => t("security.idleTimeout.minutes", v ?? "") }} />
                        </Col>
                        <Col flex="140px">
                            <IntegerInput id="idleTimeoutMinutes" value={f.value} onChange={f.onChange} onBlur={f.onBlur} min={min} max={max} unit="min" />
                        </Col>
                    </Row>
                )}
            </Field>
        </SettingsCard>
    );
}
