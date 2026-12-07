import { Checkbox, Col, DatePicker, Input, Row, Select, Tag, Tooltip } from "antd";
import dayjs from "dayjs";
import { useQuery } from "@tanstack/react-query";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { ReferenceList } from "../ReferenceList";
import { settingsKeys, type ContributionGroup, type ContributionPayer, type PayrollContributionItem } from "../api";
import { Field } from "@/components/Field.tsx";
import { MoneyInput, PercentInput } from "@/components/inputs.tsx";
import { api } from "@/lib/api.ts";
import { API_DATE_FORMAT, DATE_FORMAT, formatDate, formatMoney } from "@/lib/format.ts";
import { useSession } from "@/lib/session.ts";
import { t } from "@/i18n/t.ts";

const ENDPOINT = "/api/payroll-contributions";
const required = t("validation.required");
const GROUPS: ContributionGroup[] = ["CNSS", "CAMU", "PAYROLL_TAX", "OTHER"];
const PAYERS: ContributionPayer[] = ["EMPLOYEE", "EMPLOYER"];

const schema = z.object({
    code: z.string().refine((v) => v.trim().length > 0, required),
    name: z.string().refine((v) => v.trim().length > 0, required),
    group: z.enum(GROUPS).nullable().refine((v) => v !== null, required),
    payer: z.enum(PAYERS).nullable().refine((v) => v !== null, required),
    rate: z.number().nullable().refine((v) => v !== null, required),
    monthlyCeiling: z.number().nullable(),
    monthlyFloor: z.number().nullable(),
    enabled: z.boolean(),
    effectiveFrom: z.string().nullable().refine((v) => v !== null, required),
    legalSource: z.string().refine((v) => v.trim().length > 0, required),
    verified: z.boolean(),
});
type Values = z.input<typeof schema>;

/** The row of each code applied today: the most recent effective date not after today (domain rule inForce). */
function inForceIds(items: PayrollContributionItem[]): Set<number> {
    const today = dayjs().format(API_DATE_FORMAT);
    const best = new Map<string, PayrollContributionItem>();
    for (const c of items) {
        if (c.effectiveFrom <= today && (!best.has(c.code) || best.get(c.code)!.effectiveFrom < c.effectiveFrom)) {
            best.set(c.code, c);
        }
    }
    return new Set([...best.values()].map((c) => c.id));
}

/** Settings › Payroll › Contributions and taxes (desktop ContributionsScreen). Dated rows, never deleted. */
export function ContributionsSection() {
    const { me } = useSession();
    const currency = me?.organisation.currency ?? "XAF";
    const digits = me?.organisation.currencyDigits ?? 0;
    // Same query as the list (shared cache): which row of each code applies today.
    const all = useQuery({ queryKey: settingsKeys.list(ENDPOINT), queryFn: () => api<PayrollContributionItem[]>(ENDPOINT) });
    const current = inForceIds(all.data ?? []);
    return (
        <ReferenceList<PayrollContributionItem, Values>
            section="PAYROLL"
            titleKey="settings.contributions"
            endpoint={ENDPOINT}
            createLabelKey="contribution.create"
            editTitle={(c) => c.name}
            createdKey="contribution.created"
            updatedKey="contribution.updated"
            labelOf={(c) => c.name}
            columns={[
                { title: t("contribution.name"), dataIndex: "name",
                    render: (name: string, c) => <span><strong>{name}</strong><br /><small className="fms-muted">{c.code}</small></span> },
                { title: t("contribution.payer.short"), dataIndex: "payer", width: 110,
                    render: (p: ContributionPayer) => t(`enum.ContributionPayer.${p}`) },
                { title: t("contribution.rate"), dataIndex: "rate", width: 90, align: "right",
                    render: (r: number) => `${new Intl.NumberFormat("fr-FR", { maximumFractionDigits: 2 }).format(r)} %` },
                { title: t("contribution.ceiling.short"), dataIndex: "monthlyCeiling", width: 140, align: "right",
                    render: (v: number | null) => (v === null ? t("common.none") : formatMoney(v, currency, digits)) },
                { title: t("contribution.effectiveFrom"), dataIndex: "effectiveFrom", width: 120, render: (d: string) => formatDate(d) },
                { title: t("contribution.status"), key: "status", width: 200,
                    render: (_, c) => (
                        <span className="fms-tags">
              {!c.enabled ? <Tag>{t("contribution.notApplied")}</Tag>
                  : current.has(c.id) ? <Tag color="green">{t("contribution.inForce")}</Tag>
                      : <Tag>{t("contribution.notInForce")}</Tag>}
                            <Tooltip title={c.legalSource}>
                {c.verified ? <Tag color="blue">{t("contribution.verified.yes")}</Tag> : <Tag color="gold">{t("contribution.verified.no")}</Tag>}
              </Tooltip>
            </span>
                    ) },
            ]}
            resolver={zodResolver(schema)}
            emptyValues={() => ({ code: "", name: "", group: "OTHER", payer: "EMPLOYER", rate: null, monthlyCeiling: null,
                monthlyFloor: null, enabled: true, effectiveFrom: dayjs().format(API_DATE_FORMAT), legalSource: "", verified: false })}
            toValues={(c) => ({ code: c.code, name: c.name, group: c.group, payer: c.payer, rate: c.rate,
                monthlyCeiling: c.monthlyCeiling, monthlyFloor: c.monthlyFloor, enabled: c.enabled, effectiveFrom: c.effectiveFrom,
                legalSource: c.legalSource, verified: c.verified })}
            toBody={(v) => v}
            fields={["code", "name", "group", "payer", "rate", "monthlyCeiling", "monthlyFloor", "enabled", "effectiveFrom",
                "legalSource", "verified"]}
            renderForm={({ control }, { item }) => (
                <>
                    <div className="fms-form-section">{t("contribution.section.identity")}</div>
                    <Field control={control} name="name" label={t("contribution.name")} required>
                        {(f) => <Input {...f} id="name" maxLength={80} autoFocus />}
                    </Field>
                    <Row gutter={16}>
                        <Col span={12}>
                            <Field control={control} name="code" label={t("contribution.code")} help={t("contribution.code.help")} required>
                                {(f) => <Input {...f} id="code" maxLength={40} disabled={item !== null} />}
                            </Field>
                        </Col>
                        <Col span={12}>
                            <Field control={control} name="group" label={t("contribution.group")} help={t("contribution.group.help")} required>
                                {(f) => <Select id="group" value={f.value ?? undefined} onChange={f.onChange}
                                                options={GROUPS.map((g) => ({ value: g, label: t(`enum.ContributionGroup.${g}`) }))} />}
                            </Field>
                        </Col>
                    </Row>
                    <div className="fms-form-section">{t("contribution.section.rate")}</div>
                    <Row gutter={16}>
                        <Col span={12}>
                            <Field control={control} name="payer" label={t("contribution.payer")} required>
                                {(f) => <Select id="payer" value={f.value ?? undefined} onChange={f.onChange}
                                                options={PAYERS.map((p) => ({ value: p, label: t(`enum.ContributionPayer.${p}`) }))} />}
                            </Field>
                        </Col>
                        <Col span={12}>
                            <Field control={control} name="rate" label={t("contribution.rate")} required>
                                {(f) => <PercentInput id="rate" value={f.value} onChange={f.onChange} />}
                            </Field>
                        </Col>
                        <Col span={12}>
                            <Field control={control} name="monthlyCeiling" label={t("contribution.ceiling")} help={t("contribution.ceiling.help")}>
                                {(f) => <MoneyInput id="monthlyCeiling" value={f.value} onChange={f.onChange} />}
                            </Field>
                        </Col>
                        <Col span={12}>
                            <Field control={control} name="monthlyFloor" label={t("contribution.floor")} help={t("contribution.floor.help")}>
                                {(f) => <MoneyInput id="monthlyFloor" value={f.value} onChange={f.onChange} />}
                            </Field>
                        </Col>
                        <Col span={12}>
                            <Field control={control} name="effectiveFrom" label={t("contribution.effectiveFrom")}
                                   help={t("contribution.effectiveFrom.help")} required>
                                {(f) => (
                                    <DatePicker id="effectiveFrom" value={f.value ? dayjs(f.value) : null} format={DATE_FORMAT}
                                                onChange={(d) => f.onChange(d ? d.format(API_DATE_FORMAT) : null)} style={{ width: "100%" }} />
                                )}
                            </Field>
                        </Col>
                    </Row>
                    <Field control={control} name="enabled" help={t("contribution.enabled.help")}>
                        {(f) => <Checkbox checked={f.value} onChange={(e) => f.onChange(e.target.checked)}>{t("contribution.enabled")}</Checkbox>}
                    </Field>
                    <div className="fms-form-section">{t("contribution.section.source")}</div>
                    <Field control={control} name="legalSource" label={t("contribution.source")} required>
                        {(f) => <Input.TextArea {...f} id="legalSource" rows={3} maxLength={300} showCount />}
                    </Field>
                    <Field control={control} name="verified" help={t("contribution.verified.help")}>
                        {(f) => <Checkbox checked={f.value} onChange={(e) => f.onChange(e.target.checked)}>{t("contribution.verified.check")}</Checkbox>}
                    </Field>
                </>
            )}
        />
    );
}
