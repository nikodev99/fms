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
import { Field } from "@/components/Field";
import { MoneyInput } from "@/components/inputs";
import { FormDrawer } from "@/components/fleet/FormDrawer";
import { applyServerErrors } from "@/lib/forms";
import { API_DATE_FORMAT, DATE_FORMAT, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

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
});

type Values = z.input<typeof schema>;
type Valid = z.output<typeof schema>;
const FIELDS = Object.keys(schema.shape);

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
                vehicleId: null, driverId: null, label: "", reference: "" });
        }
    }, [open]);

    const direction = watch("direction") as Direction;
    const categoryId = watch("categoryId");
    const categoryOptions = useMemo(() => (categories.data ?? [])
        .filter((c) => c.direction === direction && c.directEntry && c.active)
        .map((c) => ({ value: c.id, label: c.name })), [categories.data, direction]);
    const category = (categories.data ?? []).find((c) => c.id === categoryId);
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
        };
        try {
            const saved = await create.mutateAsync(request);
            void message.success(t("transaction.created", formatMoney(saved.amount, saved.currency), saved.categoryName));
            onClose();
        } catch (error) {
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
                        {(f) => <Select id="categoryId" showSearch={{optionFilterProp: "label"}} value={f.value ?? undefined}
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
            </Row>
            <div className="fms-form-section">{t("transaction.section.links")}</div>
            <Row gutter={16}>
                <Col span={12}>
                    <Field control={control} name="vehicleId" label={t("transaction.vehicle")} required={category?.requiresVehicle}
                           help={category?.requiresVehicle ? t("transaction.vehicle.required.help") : t("transaction.vehicle.help")}>
                        {(f) => <Select id="vehicleId" allowClear showSearch={{optionFilterProp: "label"}} value={f.value ?? undefined}
                                        onChange={(x: number | undefined) => f.onChange(x ?? null)} options={vehicleOptions} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="driverId" label={t("transaction.driver")}>
                        {(f) => <Select id="driverId" allowClear showSearch={{optionFilterProp: "label"}} value={f.value ?? undefined}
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
        </FormDrawer>
    );
}
