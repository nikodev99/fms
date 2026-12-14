import { useEffect, useMemo, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import dayjs, { type Dayjs } from "dayjs";
import { App, Col, DatePicker, Input, Radio, Row, Select, Typography } from "antd";
import { useAccounts, useCreateTransaction, useTransactionCategories } from "./api";
import type { Direction, TransactionRequest } from "./types";
import { useVehicles } from "../vehicles/api";
import { useDrivers } from "../drivers/api";
import { useFunds } from "../funds/api";
import { useFeature } from "../settings/access";
import { useSession } from "@/lib/session";
import { Field } from "@/components/Field";
import { MoneyInput } from "@/components/inputs";
import { FormDrawer } from "@/components/fleet/FormDrawer";
import { applyServerErrors } from "@/lib/forms";
import { API_DATE_FORMAT, DATE_FORMAT, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";
import { glLabel, OWNER_GL } from "../funds/CoverSelect";
import { useCompliance } from "../docs/api";
import type { ComplianceRow } from "../docs/types";
import { ApiError } from "@/lib/api";

/** "Assurance · BZ 300 A — expire le 12/03/2027", "Visite technique · BZ 300 A — non enregistré". */
function documentLabel(r: ComplianceRow): string {
    const state = r.document === null ? t("transaction.document.missing")
        : r.document.expiresOn ? t("transaction.document.expires", dayjs(r.document.expiresOn).format(DATE_FORMAT))
            : t("transaction.document.noExpiry");
    return `${r.typeName} · ${r.ownerLabel} — ${state}`;
}

const required = t("validation.required");

const schema = z.object({
    direction: z.enum(["INFLOW", "OUTFLOW"]),
    categoryId: z.number().nullable().refine((v) => v !== null, required),
    date: z.custom<Dayjs | null>().refine((v) => v !== null && v !== undefined, required),
    accountId: z.number().nullable().refine((v) => v !== null, required),
    amount: z.number().nullable().refine((v) => v !== null && v > 0, t("validation.positive")),
    vehicleId: z.number().nullable(),
    driverId: z.number().nullable(),
    label: z.string(),
    reference: z.string(),
    /** Funds (Standard): null = the default (the category's fund, else the owner's), 0 = the owner's, else a fund. */
    fundId: z.number().nullable(),
    /** The document an outflow pays (ADR SaaS-014): key of a row of the documents table; null = none. */
    documentKey: z.string().nullable(),
    docIssuedOn: z.custom<Dayjs | null>(),
    docExpiresOn: z.custom<Dayjs | null>(),
    docNumber: z.string(),
});

type Values = z.input<typeof schema>;
type Valid = z.output<typeof schema>;
const FIELDS = Object.keys(schema.shape);
/** The server names the document's fields "document.x". */
const DOCUMENT_FIELDS: Record<string, string> = {
    document: "documentKey", "document.typeId": "documentKey", "document.number": "docNumber",
    "document.issuedOn": "docIssuedOn", "document.expiresOn": "docExpiresOn",
};

/**
 * Direct entry (instructions §4.4): the direction first, then a category of that direction (direct-entry categories
 * only: the others are fed by the modules). Never changed afterwards: reversed (owner).
 */
export function TransactionDrawer({ open, onClose }: { open: boolean; onClose: () => void }) {
    const { message } = App.useApp();
    const create = useCreateTransaction();
    const accounts = useAccounts();
    const categories = useTransactionCategories();
    const vehicles = useVehicles({});
    const drivers = useDrivers({});
    const [errors, setErrors] = useState<string[]>([]);
    const form = useForm<Values, unknown, Valid>({ resolver: zodResolver(schema) });
    const { control, watch, setValue } = form;

    useEffect(() => {
        if (open) {
            setErrors([]);
            form.reset({ direction: "OUTFLOW", categoryId: null, date: dayjs(), accountId: null, amount: null,
                vehicleId: null, driverId: null, label: "", reference: "", fundId: null, documentKey: null, docIssuedOn: null,
                docExpiresOn: null, docNumber: "" });
        }
    }, [open]);

    const direction = watch("direction") as Direction;
    const categoryId = watch("categoryId");
    const vehicleId = watch("vehicleId");
    const driverId = watch("driverId");
    const documentKey = watch("documentKey");
    // the documents listed for the chosen vehicle and driver (Documents page rows), current or missing
    const compliance = useCompliance();
    const documentRows = useMemo(() => (compliance.data ?? []).filter((r) => (r.subject === "VEHICLE" && r.ownerId === vehicleId)
        || (r.subject === "DRIVER" && r.ownerId === driverId)), [compliance.data, vehicleId, driverId]);
    const paidRow = documentRows.find((r) => r.key === documentKey) ?? null;
    useEffect(() => {
        // another vehicle or driver: the document chosen no longer belongs to them
        if (documentKey !== null && !documentRows.some((r) => r.key === documentKey)) {
            setValue("documentKey", null);
        }
    }, [documentRows, documentKey]);
    // the fund that pays an outflow: chosen by the owner and the accountant, with the funds (the cashier gets the default)
    const { me } = useSession();
    const fundsFeature = useFeature("fund_accounting");
    const choosesFund = fundsFeature.entitled && (me?.role === "OWNER" || me?.role === "ACCOUNTANT");
    const funds = useFunds(dayjs().format("YYYY-MM"), open && choosesFund);
    const categoryOptions = useMemo(() => (categories.data ?? [])
        .filter((c) => c.direction === direction && c.directEntry && c.active)
        .map((c) => ({ value: c.id, label: c.name })), [categories.data, direction]);
    const category = (categories.data ?? []).find((c) => c.id === categoryId);
    const defaultFund = funds.data?.funds.find((f) => f.id === funds.data?.categories.find((c) => c.id === categoryId)?.fundId);
    const fundOptions = useMemo(() => [
        { value: -1, label: t("transaction.fund.default", defaultFund ? glLabel(defaultFund.number, defaultFund.name)
                : glLabel(funds.data?.ownerNumber ?? OWNER_GL, t("fund.owner"))) },
        { value: 0, label: `${glLabel(funds.data?.ownerNumber ?? OWNER_GL, t("fund.owner"))} · ${formatMoney(funds.data?.owner ?? 0, funds.data?.currency ?? "XAF")}` },
        ...(funds.data?.funds ?? []).filter((f) => f.active)
            .map((f) => ({ value: f.id, label: `${glLabel(f.number, f.name)} · ${formatMoney(f.balance, funds.data?.currency ?? "XAF")}` })),
    ], [funds.data, defaultFund]);
    const accountOptions = useMemo(() => (accounts.data?.accounts ?? []).filter((a) => a.active).map((a) => ({
        value: a.id, label: `${a.name} · ${formatMoney(a.balance, a.currency)}`,
    })), [accounts.data]);
    const vehicleOptions = useMemo(() => (vehicles.data ?? []).filter((v) => v.status !== "SOLD" && v.status !== "INACTIVE")
        .map((v) => ({ value: v.id, label: `${v.registration} · ${v.make} ${v.model}` })), [vehicles.data]);
    const driverOptions = useMemo(() => (drivers.data ?? []).filter((d) => d.status !== "LEFT")
        .map((d) => ({ value: d.id, label: `${d.lastName} ${d.firstName}` })), [drivers.data]);

    const submit = form.handleSubmit(async (v) => {
        setErrors([]);
        const text = (s: string) => (s.trim() === "" ? null : s);
        const request: TransactionRequest = {
            date: v.date ? v.date.format(API_DATE_FORMAT) : null,
            direction: v.direction,
            categoryId: v.categoryId,
            accountId: v.accountId,
            amount: v.amount,
            vehicleId: v.vehicleId,
            driverId: v.driverId,
            label: text(v.label),
            reference: text(v.reference),
            fundId: v.direction === "OUTFLOW" ? v.fundId : null,
            document: v.direction === "OUTFLOW" && paidRow ? {
                typeId: paidRow.typeId,
                subject: paidRow.subject,
                number: text(v.docNumber),
                issuedOn: v.docIssuedOn ? v.docIssuedOn.format(API_DATE_FORMAT) : null,
                expiresOn: v.docExpiresOn ? v.docExpiresOn.format(API_DATE_FORMAT) : null,
            } : null,
        };
        try {
            const saved = await create.mutateAsync(request);
            void message.success(t("transaction.created", formatMoney(saved.amount, saved.currency), saved.categoryName));
            if (paidRow) {
                void message.info(t("transaction.document.renewed", paidRow.typeName, paidRow.ownerLabel));
            }
            onClose();
        } catch (error) {
            if (error instanceof ApiError) {
                for (const fe of error.fieldErrors) {
                    fe.field = DOCUMENT_FIELDS[fe.field] ?? fe.field;
                }
            }
            setErrors(applyServerErrors(error, form.setError, FIELDS));
        }
    });

    return (
        <FormDrawer title={t("transaction.create")} open={open} onClose={onClose} onSubmit={() => void submit()}
                    saving={create.isPending} errors={errors}>
            <Typography.Paragraph type="secondary">{t("transaction.create.subtitle")}</Typography.Paragraph>
            <div className="fms-form-section">{t("transaction.section.what")}</div>
            <Row gutter={16}>
                <Col span={24}>
                    <Field control={control} name="direction" label={t("transaction.direction")} required>
                        {(f) => (
                            <Radio.Group id="direction" value={f.value} optionType="button" buttonStyle="solid"
                                         onChange={(e) => { f.onChange(e.target.value); setValue("categoryId", null); }}
                                         options={[{ value: "OUTFLOW", label: t("enum.TransactionDirection.OUTFLOW") },
                                             { value: "INFLOW", label: t("enum.TransactionDirection.INFLOW") }]} />
                        )}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="categoryId" label={t("transaction.category")} required>
                        {(f) => <Select id="categoryId" showSearch={{ optionFilterProp: "label" }} value={f.value ?? undefined}
                                        onChange={(x: number) => f.onChange(x)} options={categoryOptions} loading={categories.isPending} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="date" label={t("transaction.date")} required>
                        {(f) => <DatePicker id="date" value={f.value ?? null} onChange={(d) => f.onChange(d)} format={DATE_FORMAT}
                                            disabledDate={(d) => d.isAfter(dayjs(), "day")} style={{ width: "100%" }} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="accountId" label={t("transaction.account")} required>
                        {(f) => <Select id="accountId" value={f.value ?? undefined} onChange={(x: number) => f.onChange(x)}
                                        options={accountOptions} loading={accounts.isPending} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="amount" label={t("transaction.amount")} required>
                        {(f) => <MoneyInput id="amount" value={f.value} onChange={f.onChange} onBlur={f.onBlur} />}
                    </Field>
                </Col>
                {choosesFund && direction === "OUTFLOW" && (
                    <Col span={24}>
                        <Field control={control} name="fundId" label={t("transaction.fund")} help={t("transaction.fund.help")}>
                            {(f) => <Select id="fundId" value={f.value ?? -1} onChange={(x: number) => f.onChange(x === -1 ? null : x)}
                                            options={fundOptions} loading={funds.isPending} />}
                        </Field>
                    </Col>
                )}
            </Row>
            <div className="fms-form-section">{t("transaction.section.links")}</div>
            <Row gutter={16}>
                <Col span={12}>
                    <Field control={control} name="vehicleId" label={t("transaction.vehicle")} required={category?.requiresVehicle}
                           help={category?.requiresVehicle ? t("transaction.vehicle.required.help") : t("transaction.vehicle.help")}>
                        {(f) => <Select id="vehicleId" allowClear showSearch={{ optionFilterProp: "label" }} value={f.value ?? undefined}
                                        onChange={(x: number | undefined) => f.onChange(x ?? null)} options={vehicleOptions} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="driverId" label={t("transaction.driver")}>
                        {(f) => <Select id="driverId" allowClear showSearch={{ optionFilterProp: "label" }} value={f.value ?? undefined}
                                        onChange={(x: number | undefined) => f.onChange(x ?? null)} options={driverOptions} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="reference" label={t("transaction.reference")} help={t("transaction.reference.help")}>
                        {(f) => <Input {...f} id="reference" maxLength={60} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="label" label={t("transaction.label")}>
                        {(f) => <Input {...f} id="label" maxLength={200} />}
                    </Field>
                </Col>
            </Row>
            {direction === "OUTFLOW" && (vehicleId !== null || driverId !== null) && documentRows.length > 0 && (
                <>
                    <div className="fms-form-section">{t("transaction.section.document")}</div>
                    <Row gutter={16}>
                        <Col span={24}>
                            <Field control={control} name="documentKey" label={t("transaction.document")}
                                   help={t("transaction.document.help")}>
                                {(f) => <Select id="documentKey" allowClear value={f.value ?? undefined}
                                                placeholder={t("transaction.document.none")}
                                                onChange={(x: string | undefined) => {
                                                    f.onChange(x ?? null);
                                                    const row = documentRows.find((r) => r.key === x);
                                                    setValue("docIssuedOn", watch("date") ?? dayjs());
                                                    setValue("docExpiresOn", null);
                                                    setValue("docNumber", row?.document?.number ?? "");
                                                }}
                                                options={documentRows.map((r) => ({ value: r.key, label: documentLabel(r) }))} />}
                            </Field>
                        </Col>
                        {paidRow && (
                            <>
                                <Col span={12}>
                                    <Field control={control} name="docIssuedOn" label={t("transaction.document.issuedOn")}>
                                        {(f) => <DatePicker id="docIssuedOn" value={f.value ?? null} onChange={(d) => f.onChange(d)}
                                                            format={DATE_FORMAT} style={{ width: "100%" }} />}
                                    </Field>
                                </Col>
                                <Col span={12}>
                                    <Field control={control} name="docExpiresOn" label={t("transaction.document.expiresOn")}
                                           help={t("transaction.document.expiresOn.help")}>
                                        {(f) => <DatePicker id="docExpiresOn" value={f.value ?? null} onChange={(d) => f.onChange(d)}
                                                            format={DATE_FORMAT} style={{ width: "100%" }} />}
                                    </Field>
                                </Col>
                                <Col span={24}>
                                    <Field control={control} name="docNumber" label={t("transaction.document.number")}
                                           help={t("transaction.document.number.help")}>
                                        {(f) => <Input {...f} id="docNumber" maxLength={60} />}
                                    </Field>
                                </Col>
                            </>
                        )}
                    </Row>
                </>
            )}
        </FormDrawer>
    );
}
