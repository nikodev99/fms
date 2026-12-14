import { useEffect, useState } from "react";
import { useForm, useWatch } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import dayjs, { type Dayjs } from "dayjs";
import { Alert, App, Col, DatePicker, Divider, Input, Row, Select, Typography } from "antd";
import { previewSchedule, useSaveLoan } from "./api";
import { LOAN_FREQUENCIES, type Loan, type LoanFrequency, type LoanRequest, type SchedulePreview } from "./types";
import { useAccounts } from "../treasury/api";
import { useVehicles } from "../vehicles/api";
import { Field } from "@/components/Field";
import { IntegerInput, MoneyInput, PercentInput } from "@/components/inputs";
import { FormDrawer } from "@/components/fleet/FormDrawer";
import { useModuleAccess } from "@/components/fleet/access";
import { applyServerErrors } from "@/lib/forms";
import { API_DATE_FORMAT, DATE_FORMAT, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

const required = t("validation.required");
const schema = z.object({
    lender: z.string().trim().min(1, required),
    reference: z.string(),
    purpose: z.string(),
    principal: z.number().nullable().refine((v) => v !== null && v > 0, t("validation.positive")),
    annualRate: z.number().nullable().refine((v) => v !== null, required),
    termCount: z.number().nullable().refine((v) => v !== null && v >= 1, required),
    frequency: z.enum(LOAN_FREQUENCIES).nullable().refine((v) => v !== null, required),
    firstDueDate: z.custom<Dayjs | null>().refine((v) => v !== null && v !== undefined, required),
    insurancePerInstalment: z.number().nullable(),
    bankInstalment: z.number().nullable(),
    upfrontFees: z.number().nullable(),
    disbursementAccountId: z.number().nullable(),
    disbursementDate: z.custom<Dayjs | null>(),
    vehicleIds: z.array(z.number()),
    notes: z.string(),
}).refine((v) => v.disbursementAccountId === null || (v.disbursementDate !== null && v.disbursementDate !== undefined),
    { path: ["disbursementDate"], message: required });
type Values = z.input<typeof schema>;
type Valid = z.output<typeof schema>;
const FIELDS = ["lender", "reference", "purpose", "principal", "annualRate", "termCount", "frequency", "firstDueDate",
    "insurancePerInstalment", "bankInstalment", "upfrontFees", "disbursementAccountId", "disbursementDate", "vehicleIds", "notes"];

function request(v: Values, version?: number): LoanRequest {
    const text = (s: string) => (s.trim() === "" ? null : s.trim());
    return {
        version,
        lender: v.lender.trim(),
        reference: text(v.reference),
        purpose: text(v.purpose),
        principal: v.principal,
        annualRate: v.annualRate,
        termCount: v.termCount,
        frequency: v.frequency,
        firstDueDate: v.firstDueDate ? v.firstDueDate.format(API_DATE_FORMAT) : null,
        insurancePerInstalment: v.insurancePerInstalment ?? 0,
        bankInstalment: v.bankInstalment,
        upfrontFees: v.upfrontFees ?? 0,
        disbursementAccountId: v.disbursementAccountId,
        disbursementDate: v.disbursementAccountId !== null && v.disbursementDate ? v.disbursementDate.format(API_DATE_FORMAT) : null,
        notes: text(v.notes),
        vehicleIds: v.vehicleIds,
    };
}

/**
 * New loan or correction of its terms (until an instalment is paid): the schedule is computed by the server as it is
 * typed. The disbursement becomes an inflow of the chosen account, once.
 */
export function LoanDrawer({ open, loan, onClose }: { open: boolean; loan: Loan | null; onClose: () => void }) {
    const { message } = App.useApp();
    const { editable } = useModuleAccess("LOANS");
    const save = useSaveLoan();
    const accounts = useAccounts();
    const vehicles = useVehicles({});
    const [errors, setErrors] = useState<string[]>([]);
    const [preview, setPreview] = useState<SchedulePreview | null>(null);
    const form = useForm<Values, unknown, Valid>({ resolver: zodResolver(schema) });
    const watched = useWatch({ control: form.control });
    const locked = loan?.termsLocked ?? false;
    const closed = loan !== null && loan.status !== "ACTIVE";
    const disbursed = loan?.disbursementTransactionId != null;

    useEffect(() => {
        if (!open) return;
        setErrors([]);
        setPreview(null);
        form.reset(loan ? {
            lender: loan.lender, reference: loan.reference ?? "", purpose: loan.purpose ?? "", principal: loan.principal,
            annualRate: loan.annualRate, termCount: loan.termCount, frequency: loan.frequency,
            firstDueDate: dayjs(loan.firstDueDate), insurancePerInstalment: loan.insurancePerInstalment,
            bankInstalment: loan.bankInstalment, upfrontFees: loan.upfrontFees || null,
            disbursementAccountId: loan.disbursementAccountId,
            disbursementDate: loan.disbursementDate ? dayjs(loan.disbursementDate) : null, vehicleIds: loan.vehicleIds,
            notes: loan.notes ?? "",
        } : {
            lender: "", reference: "", purpose: "", principal: null, annualRate: null, termCount: null, frequency: "MONTHLY",
            firstDueDate: null, insurancePerInstalment: null, bankInstalment: null, upfrontFees: null, disbursementAccountId: null,
            disbursementDate: dayjs(), vehicleIds: [], notes: "",
        });
    }, [open, loan]);

    // Schedule computed by the server while the terms are typed (debounced).
    const key = JSON.stringify([watched.principal, watched.annualRate, watched.termCount, watched.frequency,
        watched.firstDueDate ? (watched.firstDueDate as Dayjs).format(API_DATE_FORMAT) : null,
        watched.insurancePerInstalment, watched.bankInstalment, watched.upfrontFees]);
    useEffect(() => {
        if (!open) return;
        const v = form.getValues();
        if (!v.principal || v.annualRate === null || !v.termCount || !v.frequency || !v.firstDueDate) {
            setPreview(null);
            return;
        }
        const handle = setTimeout(() => {
            previewSchedule({ ...request({ ...v, lender: v.lender || "-" }), disbursementAccountId: null, disbursementDate: null })
                .then(setPreview).catch(() => setPreview(null));
        }, 350);
        return () => clearTimeout(handle);
    }, [key, open]);

    const submit = form.handleSubmit(async (v) => {
        setErrors([]);
        try {
            const saved = await save.mutateAsync({ id: loan?.id ?? null, request: request(v, loan?.version) });
            void message.success(loan ? t("loan.updated", saved.label) : t("loan.created", saved.label));
            onClose();
        } catch (error) {
            setErrors(applyServerErrors(error, form.setError, FIELDS));
        }
    });

    const currency = accounts.data?.currency ?? "XAF";
    const money = (v: number) => formatMoney(v, currency);
    const termsDisabled = locked || closed;

    return (
        <FormDrawer title={loan ? t("loan.edit", loan.label) : t("loan.create")} open={open} onClose={onClose} width={680}
                    onSubmit={() => void submit()} saving={save.isPending} errors={errors} readOnly={!editable || closed}>
            {locked && !closed && <Alert type="info" showIcon style={{ marginBottom: 12 }} title={t("loan.termsLocked.help")} />}
            <Divider titlePlacement="start">{t("loan.section.lender")}</Divider>
            <Row gutter={16}>
                <Col span={12}>
                    <Field control={form.control} name="lender" label={t("loan.lender")} required>
                        {(f) => <Input {...f} id="lender" maxLength={80} placeholder={t("loan.lender.prompt")} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={form.control} name="reference" label={t("loan.reference")}>
                        {(f) => <Input {...f} id="reference" maxLength={60} />}
                    </Field>
                </Col>
                <Col span={24}>
                    <Field control={form.control} name="purpose" label={t("loan.purpose")}>
                        {(f) => <Input {...f} id="purpose" maxLength={200} />}
                    </Field>
                </Col>
            </Row>
            <Divider titlePlacement="start">{t("loan.section.terms")}</Divider>
            <Row gutter={16}>
                <Col span={12}>
                    <Field control={form.control} name="principal" label={t("loan.principal")} required>
                        {(f) => <MoneyInput id="principal" value={f.value} onChange={f.onChange} onBlur={f.onBlur} disabled={termsDisabled} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={form.control} name="annualRate" label={t("loan.annualRate")} required help={t("loan.annualRate.help")}>
                        {(f) => <PercentInput id="annualRate" value={f.value} onChange={f.onChange} onBlur={f.onBlur} disabled={termsDisabled} />}
                    </Field>
                </Col>
                <Col span={8}>
                    <Field control={form.control} name="termCount" label={t("loan.termCount")} required>
                        {(f) => <IntegerInput id="termCount" value={f.value} onChange={f.onChange} onBlur={f.onBlur} min={1} max={600}
                                              disabled={termsDisabled} />}
                    </Field>
                </Col>
                <Col span={8}>
                    <Field control={form.control} name="frequency" label={t("loan.frequency")} required>
                        {(f) => <Select id="frequency" value={f.value ?? undefined} onChange={(x: LoanFrequency) => f.onChange(x)}
                                        disabled={termsDisabled}
                                        options={LOAN_FREQUENCIES.map((x) => ({ value: x, label: t(`enum.LoanFrequency.${x}`) }))} />}
                    </Field>
                </Col>
                <Col span={8}>
                    <Field control={form.control} name="firstDueDate" label={t("loan.firstDueDate")} required>
                        {(f) => <DatePicker id="firstDueDate" value={f.value ?? null} onChange={(d) => f.onChange(d)} format={DATE_FORMAT}
                                            style={{ width: "100%" }} disabled={termsDisabled} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={form.control} name="insurancePerInstalment" label={t("loan.insurance")} help={t("loan.insurance.help")}>
                        {(f) => <MoneyInput id="insurancePerInstalment" value={f.value} onChange={f.onChange} onBlur={f.onBlur}
                                            disabled={termsDisabled} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={form.control} name="bankInstalment" label={t("loan.bankInstalment")} help={t("loan.bankInstalment.help")}>
                        {(f) => <MoneyInput id="bankInstalment" value={f.value} onChange={f.onChange} onBlur={f.onBlur}
                                            disabled={termsDisabled} />}
                    </Field>
                </Col>
            </Row>
            <Alert type={preview ? "success" : "info"} showIcon style={{ marginBottom: 16 }}
                   title={preview ? t("loan.preview", money(preview.annuity), money(preview.insurance), money(preview.instalment),
                       money(preview.lastInstalment), money(preview.totalInterest)) : t("loan.preview.incomplete")}
                   description={preview && (preview.impliedRate != null || preview.upfrontFees > 0) ? (
                       <>
                           {preview.upfrontFees > 0 && <div>{t("loan.preview.received", money(preview.received), money(preview.upfrontFees))}</div>}
                           {preview.impliedRate != null
                               && <div>{t("loan.preview.implied", preview.impliedRate.toLocaleString("fr-FR", { maximumFractionDigits: 2 }))}</div>}
                       </>
                   ) : undefined} />
            <Divider titlePlacement="start">{t("loan.section.vehicles")}</Divider>
            <Field control={form.control} name="vehicleIds" label={t("loan.vehicles")} help={t("loan.vehicles.help")}>
                {(f) => <Select id="vehicleIds" mode="multiple" allowClear showSearch={{ optionFilterProp: "label" }} value={f.value}
                                onChange={(x: number[]) => f.onChange(x)} loading={vehicles.isPending}
                                options={(vehicles.data ?? []).map((v) => ({ value: v.id, label: v.registration }))} />}
            </Field>
            <Divider titlePlacement="start">{t("loan.section.disbursement")}</Divider>
            <Row gutter={16}>
                <Col span={12}>
                    <Field control={form.control} name="disbursementAccountId" label={t("loan.disbursementAccount")}
                           help={t("loan.disbursementAccount.help")}>
                        {(f) => <Select id="disbursementAccountId" allowClear value={f.value ?? undefined} disabled={disbursed}
                                        onChange={(x: number | undefined) => f.onChange(x ?? null)} loading={accounts.isPending}
                                        options={(accounts.data?.accounts ?? []).filter((a) => a.active).map((a) => ({ value: a.id, label: a.name }))} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={form.control} name="disbursementDate" label={t("loan.disbursementDate")}>
                        {(f) => <DatePicker id="disbursementDate" value={f.value ?? null} onChange={(d) => f.onChange(d)}
                                            format={DATE_FORMAT} style={{ width: "100%" }} disabled={disbursed || watched.disbursementAccountId == null}
                                            disabledDate={(d) => d.isAfter(dayjs(), "day")} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={form.control} name="upfrontFees" label={t("loan.upfrontFees")} help={t("loan.upfrontFees.help")}>
                        {(f) => <MoneyInput id="upfrontFees" value={f.value} onChange={f.onChange} onBlur={f.onBlur} disabled={disbursed} />}
                    </Field>
                </Col>
                <Col span={24}>
                    <Field control={form.control} name="notes" label={t("loan.notes")}>
                        {(f) => <Input.TextArea {...f} id="notes" maxLength={1000} autoSize={{ minRows: 2 }} />}
                    </Field>
                </Col>
            </Row>
            <Typography.Text type="secondary">{t("loan.form.footnote")}</Typography.Text>
        </FormDrawer>
    );
}
