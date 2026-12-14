import { Alert, Checkbox, Input, Select, Space, Tag, Typography } from "antd";
import { LockOutlined } from "@ant-design/icons";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { ActiveTag, ReferenceList } from "../ReferenceList";
import { lowestPlan, PlanLock, useFeature } from "../access";
import {
    ADVANCED_BASES, ALLOCATION_BASES, ALLOCATION_PURPOSES, isPercentBasis,
    type AllocationBasis, type AllocationPurpose, type AllocationRuleItem,
} from "../api";
import { Field } from "@/components/Field";
import { MoneyInput, PercentInput } from "@/components/inputs";
import { formatMoney } from "@/lib/format";
import { useSession } from "@/lib/session";
import { useQueryClient } from "@tanstack/react-query";
import { setRuleCategories } from "../../funds/api";
import { useEnvelopes } from "../../funds/CoverSelect";
import { t } from "@/i18n/t";
import { useVehicles } from "../../vehicles/api";

const required = t("validation.required");
const schema = z.object({
    name: z.string().refine((v) => v.trim().length > 0, required),
    purpose: z.enum(ALLOCATION_PURPOSES).nullable().refine((v) => v !== null, required),
    basis: z.enum(ALLOCATION_BASES).nullable().refine((v) => v !== null, required),
    rate: z.number().nullable(),
    amount: z.number().nullable(),
    active: z.boolean(),
    method: z.string().refine((v) => v.trim().length > 0, required),
    /** Outflow categories this provision pays (its envelope, Standard). */
    categoryIds: z.array(z.number()),
    vehicleId: z.number().nullable(),
});

/**
 * Purposes the application computes itself (ADR SaaS-010): driver pay and charges (Salaries, Taxes), taxes (company
 * taxes), loans (the schedules). A rule for them would count them twice: they cannot be chosen.
 */
const COMPUTED: AllocationPurpose[] = ["DRIVER_PAY", "PAYROLL_CHARGES", "TAXES", "LOAN_REPAYMENT"];
type Values = z.input<typeof schema>;

/**
 * Settings › Payroll and provisions › Provisions (desktop AllocationRulesScreen). Bases beyond "% of collections" and
 * "fixed amount per month" need the advanced_provisions feature (Standard): proposed with a lock. A rule on such a
 * basis created before a downgrade stays, and can still be switched off.
 */
export function ProvisionsSection() {
    const { me } = useSession();
    const currency = me?.organisation.currency ?? "XAF";
    const digits = me?.organisation.currencyDigits ?? 0;
    const advanced = useFeature("advanced_provisions");
    const perVehicle = useFeature("vehicle_provisions");
    const vehicles = useVehicles({});
    const registration = (id: number) => vehicles.data?.find((v) => v.id === id)?.registration ?? `#${id}`;
    const client = useQueryClient();
    const { reader, feature: envelopes, funds } = useEnvelopes();
    const coverable = reader && envelopes.entitled;
    const coveredBy = (ruleId: number) => funds.data?.funds.find((f) => f.allocationRuleId === ruleId)?.categoryIds ?? [];
    const categoryName = (id: number) => funds.data?.categories.find((c) => c.id === id)?.name ?? `#${id}`;

    const valueLabel = (r: AllocationRuleItem) => {
        if (isPercentBasis(r.basis)) {
            return `${new Intl.NumberFormat("fr-FR", { maximumFractionDigits: 2 }).format(r.rate ?? 0)} %`;
        }
        const amount = formatMoney(r.amount, currency, digits);
        return r.basis === "PER_KM" ? t("allocation.value.perKm", amount)
            : r.basis === "FIXED_MONTHLY_PER_VEHICLE" ? t("allocation.value.perVehicle", amount) : t("allocation.value.monthly", amount);
    };

    return (
        <ReferenceList<AllocationRuleItem, Values>
            section="PROVISIONS"
            titleKey="settings.provisions"
            descriptionKey="allocation.description"
            endpoint="/api/allocation-rules"
            createLabelKey="allocation.create"
            editTitle={(r) => t("allocation.edit", r.name)}
            createdKey="allocation.created"
            updatedKey="allocation.updated"
            labelOf={(r) => r.name}
            columns={[
                { title: t("allocation.name"), dataIndex: "name" },
                { title: t("allocation.purpose"), dataIndex: "purpose", width: 190,
                    render: (p: AllocationPurpose) => t(`enum.AllocationPurpose.${p}`) },
                { title: t("allocation.basis"), dataIndex: "basis",
                    render: (b: AllocationBasis, r) => (
                        <Space size={4}>
                            {t(`enum.AllocationBasis.${b}`)}
                            {r.advanced && !advanced.entitled && <Tag icon={<LockOutlined />} color="gold">{lowestPlan(advanced.availableIn)}</Tag>}
                        </Space>
                    ) },
                { title: t("allocation.value"), key: "value", width: 170, align: "right", render: (_, r) => valueLabel(r) },
                { title: t("allocation.vehicle"), dataIndex: "vehicleId", width: 140, onCell: () => ({ className: "fms-nowrap" }), render: (v: number | null) => (
                        v === null ? <Typography.Text type="secondary">{t("allocation.vehicle.fleet")}</Typography.Text> : <Tag>{registration(v)}</Tag>
                    ) },
                ...(coverable ? [{ title: t("allocation.categories"), key: "categories",
                    render: (_: unknown, r: AllocationRuleItem) => {
                        const ids = coveredBy(r.id);
                        return ids.length === 0 ? <Typography.Text type="secondary">—</Typography.Text>
                            : <Space size={[4, 4]} wrap>{ids.map((id) => <Tag key={id}>{categoryName(id)}</Tag>)}</Space>;
                    } }] : []),
                { title: t("common.status"), dataIndex: "active", width: 110, render: (a: boolean, r: AllocationRuleItem) => (
                        COMPUTED.includes(r.purpose) ? <Tag>{t("allocation.computed.tag")}</Tag> : <ActiveTag active={a} />) },
            ]}
            header={<Alert type="info" showIcon style={{ marginBottom: 12 }} title={t("allocation.computed.notice")} />}
            afterSave={async (saved, values) => {
                if (coverable && values.active && !COMPUTED.includes(saved.purpose)) {
                    await setRuleCategories(saved.id, values.categoryIds);
                    await client.invalidateQueries({ queryKey: ["funds"] });
                }
            }}
            resolver={zodResolver(schema)}
            emptyValues={() => ({ name: "", purpose: "MAINTENANCE", basis: "COLLECTIONS_PERCENT", rate: null, amount: null,
                active: true, method: "", categoryIds: [], vehicleId: null })}
            toValues={(r) => ({ name: r.name, purpose: r.purpose, basis: r.basis, rate: r.rate, amount: r.amount,
                active: r.active, method: r.method, categoryIds: coveredBy(r.id), vehicleId: r.vehicleId })}
            toBody={({ categoryIds: _covered, ...v }) => ({ ...v, rate: isPercentBasis(v.basis) ? v.rate : null,
                amount: isPercentBasis(v.basis) ? null : v.amount })}
            fields={["name", "purpose", "basis", "rate", "amount", "active", "method", "categoryIds", "vehicleId"]}
            renderForm={({ control, watch }) => {
                const basis = watch("basis");
                return (
                    <>
                        <Field control={control} name="name" label={t("allocation.name")} required>
                            {(f) => <Input {...f} id="name" maxLength={60} autoFocus />}
                        </Field>
                        <Field control={control} name="purpose" label={t("allocation.purpose")} required>
                            {(f) => <Select id="purpose" value={f.value ?? undefined} onChange={f.onChange}
                                            options={ALLOCATION_PURPOSES.map((p) => ({
                                                value: p,
                                                disabled: COMPUTED.includes(p) && f.value !== p,
                                                label: COMPUTED.includes(p) ? `${t(`enum.AllocationPurpose.${p}`)} — ${t("allocation.computed.tag")}`
                                                    : t(`enum.AllocationPurpose.${p}`),
                                            }))} />}
                        </Field>
                        <Field control={control} name="basis" label={t("allocation.basis")} required
                               extra={basis && ADVANCED_BASES.includes(basis) ? <PlanLock feature="advanced_provisions" /> : null}>
                            {(f) => (
                                <Select id="basis" value={f.value ?? undefined} onChange={f.onChange}
                                        options={ALLOCATION_BASES.map((b) => {
                                            const locked = ADVANCED_BASES.includes(b) && !advanced.entitled;
                                            return {
                                                value: b,
                                                disabled: locked && f.value !== b,
                                                label: (
                                                    <Space size={6}>
                                                        {t(`enum.AllocationBasis.${b}`)}
                                                        {locked && <Tag icon={<LockOutlined />} color="gold">{lowestPlan(advanced.availableIn)}</Tag>}
                                                    </Space>
                                                ),
                                            };
                                        })} />
                            )}
                        </Field>
                        {isPercentBasis(basis) ? (
                            <Field control={control} name="rate" label={t("allocation.rate")} help={t("allocation.rate.help")} required>
                                {(f) => <PercentInput id="rate" value={f.value} onChange={f.onChange} />}
                            </Field>
                        ) : (
                            <Field control={control} name="amount" label={t("allocation.amount")} required>
                                {(f) => <MoneyInput id="amount" value={f.value} onChange={f.onChange} />}
                            </Field>
                        )}
                        <Field control={control} name="vehicleId" label={t("allocation.vehicle")}
                               help={t("allocation.vehicle.help")}
                               extra={!perVehicle.entitled ? <PlanLock feature="vehicle_provisions" /> : null}>
                            {(f) => (
                                <Select id="vehicleId" allowClear value={f.value ?? undefined} onChange={(v) => f.onChange(v ?? null)}
                                        disabled={!perVehicle.entitled && f.value === null} placeholder={t("allocation.vehicle.fleet")}
                                        showSearch={{optionFilterProp:"label"}} loading={vehicles.isPending}
                                        options={(vehicles.data ?? []).filter((v) => v.id === f.value || (v.status !== "SOLD" && v.status !== "INACTIVE"))
                                            .map((v) => ({ value: v.id, label: `${v.registration} · ${v.make} ${v.model}` }))} />
                            )}
                        </Field>
                        <Field control={control} name="method" label={t("allocation.method")} help={t("allocation.method.help")} required>
                            {(f) => <Input.TextArea {...f} id="method" rows={2} maxLength={500} />}
                        </Field>
                        <Field control={control} name="categoryIds" label={t("allocation.categories")}
                               help={coverable ? t("allocation.categories.help") : undefined}
                               extra={!envelopes.entitled ? <PlanLock feature="fund_accounting" /> : null}>
                            {(f) => (
                                <Select id="categoryIds" mode="multiple" value={f.value} onChange={f.onChange} disabled={!coverable}
                                        showSearch={{optionFilterProp:"label"}} placeholder={t("fund.owner")}
                                        options={(funds.data?.categories ?? []).map((c) => ({ value: c.id, label: c.name }))} />
                            )}
                        </Field>
                        <Field control={control} name="active">
                            {(f) => <Checkbox checked={f.value} onChange={(e) => f.onChange(e.target.checked)}>{t("reference.active")}</Checkbox>}
                        </Field>
                    </>
                );
            }}
        />
    );
}
