import { Alert, Checkbox, Col, DatePicker, Input, Row } from "antd";
import dayjs from "dayjs";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { useQueryClient } from "@tanstack/react-query";
import { useSettingsSection, SettingsCard } from "../SettingsForm";
import { ReferenceList } from "../ReferenceList";
import { useIncompleteItsScales, type ItsBandItem, type ItsSettingsForm } from "../api";
import { Field } from "@/components/Field.tsx";
import { MoneyInput, PercentInput } from "@/components/inputs.tsx";
import { API_DATE_FORMAT, DATE_FORMAT, formatDate, formatMoney } from "@/lib/format.ts";
import { useSession } from "@/lib/session.ts";
import { t } from "@/i18n/t.ts";

type Values = Omit<ItsSettingsForm, "version">;

/** Settings › Payroll › ITS: rules outside the scale, then the scale per part (desktop ItsSection + ItsBandsScreen). */
export function ItsSection() {
    const state = useSettingsSection<ItsSettingsForm, Values>({
        name: "its",
        section: "PAYROLL",
        toValues: ({ version: _version, ...values }) => ({ ...values, legalSource: values.legalSource ?? "" }),
        toBody: (values, loaded) => ({ ...values, version: loaded.version }),
        fields: ["enabled", "abatement", "minimumTax", "legalSource"],
        savedKey: "its.saved",
    });
    const { control } = state.form;
    return (
        <>
            <SettingsCard titleKey="settings.its" descriptionKey="its.description" section="PAYROLL" state={state}>
                <Field control={control} name="enabled" help={t("its.enabled.help")}>
                    {(f) => <Checkbox checked={f.value} onChange={(e) => f.onChange(e.target.checked)}>{t("its.enabled")}</Checkbox>}
                </Field>
                <Row gutter={16}>
                    <Col xs={24} md={12}>
                        <Field control={control} name="abatement" label={t("its.abatement")} help={t("its.abatement.help")} required>
                            {(f) => <PercentInput id="abatement" value={f.value} onChange={f.onChange} />}
                        </Field>
                    </Col>
                    <Col xs={24} md={12}>
                        <Field control={control} name="minimumTax" label={t("its.minimumTax")} help={t("its.minimumTax.help")} required>
                            {(f) => <MoneyInput id="minimumTax" value={f.value} onChange={f.onChange} />}
                        </Field>
                    </Col>
                </Row>
                <Field control={control} name="legalSource" label={t("its.source")} required>
                    {(f) => <Input.TextArea {...f} value={f.value ?? ""} id="legalSource" rows={2} maxLength={300} showCount />}
                </Field>
            </SettingsCard>
            <ItsBands />
        </>
    );
}

const required = t("validation.required");
const bandSchema = z.object({
    effectiveFrom: z.string().nullable().refine((v) => v !== null, required),
    upTo: z.number().nullable(),
    rate: z.number().nullable(),
    fixedAmount: z.number().nullable(),
});
type BandValues = z.input<typeof bandSchema>;

function ItsBands() {
    const { me } = useSession();
    const client = useQueryClient();
    const currency = me?.organisation.currency ?? "XAF";
    const digits = me?.organisation.currencyDigits ?? 0;
    const incomplete = useIncompleteItsScales();
    const money = (v: number | null) => (v === null ? "" : formatMoney(v, currency, digits));

    return (
        <ReferenceList<ItsBandItem, BandValues>
            section="PAYROLL"
            titleKey="its.bands.title"
            endpoint="/api/its-bands"
            createLabelKey="its.band.create"
            editTitle={() => t("its.band.edit")}
            createdKey="its.band.created"
            updatedKey="its.band.updated"
            labelOf={() => ""}
            onChanged={() => void client.invalidateQueries({ queryKey: ["settings", "list", "/api/its-bands", "incomplete"] })}
            header={(incomplete.data ?? []).length > 0 && (
                <Alert type="warning" showIcon style={{ marginBottom: 12 }}
                       title={t("its.scale.incomplete", (incomplete.data ?? []).map(formatDate).join(", "))} />
            )}
            columns={[
                { title: t("its.band.effectiveFrom"), dataIndex: "effectiveFrom", width: 130, render: (d: string) => formatDate(d) },
                { title: t("its.band.upTo"), dataIndex: "upTo", align: "right",
                    render: (v: number | null) => (v === null ? t("its.band.noLimit") : money(v)) },
                { title: t("its.band.tax"), key: "tax", align: "right",
                    render: (_, b) => (b.fixedAmount !== null ? t("its.band.fixed", money(b.fixedAmount))
                        : `${new Intl.NumberFormat("fr-FR", { maximumFractionDigits: 2 }).format(b.rate ?? 0)} %`) },
            ]}
            resolver={zodResolver(bandSchema)}
            emptyValues={() => ({ effectiveFrom: dayjs().startOf("year").format(API_DATE_FORMAT), upTo: null, rate: null, fixedAmount: null })}
            toValues={(b) => ({ effectiveFrom: b.effectiveFrom, upTo: b.upTo, rate: b.rate, fixedAmount: b.fixedAmount })}
            toBody={(v) => v}
            fields={["effectiveFrom", "upTo", "rate", "fixedAmount"]}
            renderForm={({ control }) => (
                <>
                    <Field control={control} name="effectiveFrom" label={t("its.band.effectiveFrom")} required>
                        {(f) => (
                            <DatePicker id="effectiveFrom" value={f.value ? dayjs(f.value) : null} format={DATE_FORMAT}
                                        onChange={(d) => f.onChange(d ? d.format(API_DATE_FORMAT) : null)} style={{ width: "100%" }} />
                        )}
                    </Field>
                    <Field control={control} name="upTo" label={t("its.band.upTo")} help={t("its.band.upTo.help")}>
                        {(f) => <MoneyInput id="upTo" value={f.value} onChange={f.onChange} />}
                    </Field>
                    <Row gutter={16}>
                        <Col span={12}>
                            <Field control={control} name="rate" label={t("its.band.rate")} help={t("its.band.rate.help")}>
                                {(f) => <PercentInput id="rate" value={f.value} onChange={f.onChange} />}
                            </Field>
                        </Col>
                        <Col span={12}>
                            <Field control={control} name="fixedAmount" label={t("its.band.fixedAmount")}>
                                {(f) => <MoneyInput id="fixedAmount" value={f.value} onChange={f.onChange} />}
                            </Field>
                        </Col>
                    </Row>
                </>
            )}
        />
    );
}
