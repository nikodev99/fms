import { Checkbox, Input, Select } from "antd";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { ActiveTag, ReferenceList } from "../ReferenceList";
import { TAX_PERIODICITIES, type CompanyTaxItem, type TaxPeriodicity } from "../../funds/types";
import { Field } from "@/components/Field";
import { MoneyInput } from "@/components/inputs";
import { formatMoney } from "@/lib/format";
import { useSession } from "@/lib/session";
import { t } from "@/i18n/t";

const required = t("validation.required");
const schema = z.object({
    name: z.string().refine((v) => v.trim().length > 0, required),
    amount: z.number().nullable().refine((v) => v !== null && v > 0, t("validation.positive")),
    periodicity: z.enum(TAX_PERIODICITIES),
    active: z.boolean(),
    notes: z.string(),
});
type Values = z.input<typeof schema>;

/**
 * Settings › Payroll and provisions › Company taxes (ADR SaaS-010, every plan): what the owner pays for his company
 * (patente, flat tax…). Amounts typed by him; the Taxes envelope takes the share of each day (Standard), the month's
 * plan shows it (Basic).
 */
export function CompanyTaxesSection() {
    const { me } = useSession();
    const currency = me?.organisation.currency ?? "XAF";
    const digits = me?.organisation.currencyDigits ?? 0;
    return (
        <ReferenceList<CompanyTaxItem, Values>
            section="PAYROLL"
            titleKey="settings.companyTaxes"
            descriptionKey="companyTax.description"
            endpoint="/api/company-taxes"
            createLabelKey="companyTax.create"
            editTitle={(x) => t("companyTax.edit", x.name)}
            createdKey="companyTax.created"
            updatedKey="companyTax.updated"
            labelOf={(x) => x.name}
            deletable
            columns={[
                { title: t("companyTax.name"), dataIndex: "name" },
                { title: t("companyTax.amount"), key: "amount", align: "right", width: 220,
                    render: (_, x) => `${formatMoney(x.amount, currency, digits)} ${t(`companyTax.per.${x.periodicity}`)}` },
                { title: t("common.status"), dataIndex: "active", width: 110, render: (a: boolean) => <ActiveTag active={a} /> },
            ]}
            resolver={zodResolver(schema)}
            emptyValues={() => ({ name: "", amount: null, periodicity: "YEARLY", active: true, notes: "" })}
            toValues={(x) => ({ name: x.name, amount: x.amount, periodicity: x.periodicity, active: x.active, notes: x.notes ?? "" })}
            toBody={(v) => ({ ...v, notes: v.notes.trim() === "" ? null : v.notes })}
            fields={["name", "amount", "periodicity", "active", "notes"]}
            renderForm={({ control }) => (
                <>
                    <Field control={control} name="name" label={t("companyTax.name")} help={t("companyTax.name.help")} required>
                        {(f) => <Input {...f} id="name" maxLength={80} autoFocus />}
                    </Field>
                    <Field control={control} name="amount" label={t("companyTax.amount")} help={t("companyTax.amount.help")} required>
                        {(f) => <MoneyInput id="amount" value={f.value} onChange={f.onChange} />}
                    </Field>
                    <Field control={control} name="periodicity" label={t("companyTax.periodicity")} required>
                        {(f) => (
                            <Select id="periodicity" value={f.value} onChange={f.onChange}
                                    options={TAX_PERIODICITIES.map((p: TaxPeriodicity) => ({ value: p, label: t(`enum.TaxPeriodicity.${p}`) }))} />
                        )}
                    </Field>
                    <Field control={control} name="notes" label={t("companyTax.notes")}>
                        {(f) => <Input.TextArea {...f} id="notes" rows={2} maxLength={500} />}
                    </Field>
                    <Field control={control} name="active">
                        {(f) => <Checkbox checked={f.value} onChange={(e) => f.onChange(e.target.checked)}>{t("reference.active")}</Checkbox>}
                    </Field>
                </>
            )}
        />
    );
}
