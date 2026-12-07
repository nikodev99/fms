import { useEffect } from "react";
import { Col, Row, Select } from "antd";
import { useQueryClient } from "@tanstack/react-query";
import { useSettingsSection, SettingsCard } from "../SettingsForm";
import type { RegionalForm } from "../api";
import { Field } from "@/components/Field.tsx";
import { getSession, updateMe } from "@/lib/session.ts";
import { hasKey, t } from "@/i18n/t.ts";

interface Values {
    country: string | null;
    currency: string | null;
    timeZone: string | null;
}

/** Time zones of the browser, Africa first (the market), then the others. */
function zones(): string[] {
    const all = typeof Intl.supportedValuesOf === "function" ? Intl.supportedValuesOf("timeZone") : ["Africa/Brazzaville"];
    return [...all.filter((z) => z.startsWith("Africa/")), ...all.filter((z) => !z.startsWith("Africa/"))];
}

/** Settings › General › Region (desktop RegionalSection). On the SaaS a change applies at once. */
export function RegionalSection() {
    const client = useQueryClient();
    const state = useSettingsSection<RegionalForm, Values>({
        name: "regional",
        section: "REGIONAL",
        toValues: (f) => ({ country: f.country, currency: f.currency, timeZone: f.timeZone }),
        toBody: (v, loaded) => ({ version: loaded.version, country: v.country, currency: v.currency, timeZone: v.timeZone }),
        fields: ["country", "currency", "timeZone"],
        savedKey: "regional.savedWeb",
    });
    const loaded = state.loaded;
    const { control } = state.form;

    // Amounts on every screen use the organisation currency: refresh what the session knows after a change.
    useEffect(() => {
        const me = getSession().me;
        if (loaded && me && (me.organisation.currency !== loaded.currency || me.organisation.timeZone !== loaded.timeZone
            || me.organisation.currencyDigits !== loaded.currencyDigits)) {
            updateMe({ ...me, organisation: { ...me.organisation, currency: loaded.currency,
                    currencyDigits: loaded.currencyDigits, timeZone: loaded.timeZone } });
            void client.invalidateQueries({ queryKey: ["vehicles"] });
        }
    }, [loaded]);

    return (
        <SettingsCard titleKey="settings.regional" descriptionKey="regional.descriptionWeb" section="REGIONAL" state={state}>
            <Row gutter={16}>
                <Col xs={24} md={12}>
                    <Field control={control} name="country" label={t("regional.country")} required>
                        {(f) => (
                            <Select id="country" value={f.value ?? undefined} onChange={f.onChange}
                                    options={(loaded?.countries ?? []).map((c) => ({ value: c, label: hasKey(`country.${c}`) ? t(`country.${c}`) : c }))} />
                        )}
                    </Field>
                </Col>
                <Col xs={24} md={12}>
                    <Field control={control} name="currency" label={t("regional.currency")} required
                           help={loaded?.currencyLocked ? t("regional.currency.lockedHelp") : t("regional.currency.helpWeb")}>
                        {(f) => (
                            <Select id="currency" value={f.value ?? undefined} onChange={f.onChange} disabled={loaded?.currencyLocked}
                                    options={(loaded?.currencies ?? []).map((c) => ({ value: c.code, label: t(`regional.currency.${c.code}`) }))} />
                        )}
                    </Field>
                </Col>
                <Col xs={24} md={12}>
                    <Field control={control} name="timeZone" label={t("regional.zone")} help={t("regional.zone.helpWeb")} required>
                        {(f) => (
                            <Select id="timeZone" showSearch value={f.value ?? undefined} onChange={f.onChange}
                                    options={zones().map((z) => ({ value: z, label: z }))} />
                        )}
                    </Field>
                </Col>
            </Row>
        </SettingsCard>
    );
}
