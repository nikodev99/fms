import { useEffect, useMemo, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import dayjs, { type Dayjs } from "dayjs";
import { App, Col, DatePicker, Input, Row, Select, Typography } from "antd";
import { useGrantAdvance, useRepayAdvance } from "./api";
import { useAccounts } from "../treasury/api";
import { useDrivers } from "../drivers/api";
import { useDriverAccounts } from "../collections/api";
import { Field } from "@/components/Field";
import { MoneyInput } from "@/components/inputs";
import { FormDrawer } from "@/components/fleet/FormDrawer";
import { applyServerErrors } from "@/lib/forms";
import { API_DATE_FORMAT, DATE_FORMAT, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

const required = t("validation.required");
const schema = z.object({
    driverId: z.number().nullable().refine((v) => v !== null, required),
    accountId: z.number().nullable().refine((v) => v !== null, required),
    date: z.custom<Dayjs | null>().refine((v) => v !== null && v !== undefined, required),
    amount: z.number().nullable().refine((v) => v !== null && v > 0, t("validation.positive")),
    label: z.string(),
});
type Values = z.input<typeof schema>;
type Valid = z.output<typeof schema>;
const FIELDS = ["driverId", "accountId", "date", "amount", "label"];

/** Advance paid to a driver (outflow + debt on his account), or an advance he repays (inflow). */
export function AdvanceDrawer({ mode, onClose }: { mode: "grant" | "repay" | null; onClose: () => void }) {
    const { message } = App.useApp();
    const grant = useGrantAdvance();
    const repay = useRepayAdvance();
    const accounts = useAccounts();
    const drivers = useDrivers({});
    const driverAccounts = useDriverAccounts();
    const [errors, setErrors] = useState<string[]>([]);
    const form = useForm<Values, unknown, Valid>({ resolver: zodResolver(schema) });
    const driverId = form.watch("driverId");

    useEffect(() => {
        if (mode) {
            setErrors([]);
            form.reset({ driverId: null, accountId: null, date: dayjs(), amount: null, label: "" });
        }
    }, [mode]);

    const advanceDue = useMemo(() => driverAccounts.data?.rows.find((r) => r.driverId === driverId)?.advance ?? 0,
        [driverAccounts.data, driverId]);
    const currency = accounts.data?.currency ?? "XAF";

    const submit = form.handleSubmit(async (v) => {
        setErrors([]);
        const request = {
            driverId: v.driverId, accountId: v.accountId, date: v.date ? v.date.format(API_DATE_FORMAT) : null,
            amount: v.amount, label: v.label.trim() === "" ? null : v.label.trim(),
        };
        try {
            const saved = mode === "grant" ? await grant.mutateAsync(request) : await repay.mutateAsync(request);
            void message.success(mode === "grant"
                ? t("advance.created", formatMoney(saved.amount, saved.currency), saved.driverName ?? "")
                : t("advance.repaid", formatMoney(saved.amount, saved.currency)));
            onClose();
        } catch (error) {
            setErrors(applyServerErrors(error, form.setError, FIELDS));
        }
    });

    const driverOptions = (drivers.data ?? [])
        .filter((d) => mode === "repay" || d.status === "ACTIVE")
        .map((d) => ({ value: d.id, label: `${d.lastName} ${d.firstName}` }));

    return (
        <FormDrawer title={mode === "repay" ? t("advance.repay") : t("advance.create")} open={mode !== null} onClose={onClose}
                    onSubmit={() => void submit()} saving={grant.isPending || repay.isPending} errors={errors}>
            <Typography.Paragraph type="secondary">
                {mode === "repay" ? t("advance.repay.subtitle") : t("advance.create.subtitle")}
            </Typography.Paragraph>
            <Row gutter={16}>
                <Col span={24}>
                    <Field control={form.control} name="driverId" label={t("advance.driver")} required
                           help={driverId ? t("advance.due", formatMoney(advanceDue, currency)) : undefined}>
                        {(f) => <Select id="driverId" showSearch={{ optionFilterProp: "label" }} value={f.value ?? undefined}
                                        onChange={(x: number) => f.onChange(x)} options={driverOptions} loading={drivers.isPending} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={form.control} name="accountId" label={t("advance.account")} required>
                        {(f) => <Select id="accountId" value={f.value ?? undefined} onChange={(x: number) => f.onChange(x)}
                                        loading={accounts.isPending} options={(accounts.data?.accounts ?? []).filter((a) => a.active).map((a) => ({
                            value: a.id, label: `${a.name} · ${formatMoney(a.balance, a.currency)}` }))} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={form.control} name="date" label={t("advance.date")} required>
                        {(f) => <DatePicker id="date" value={f.value ?? null} onChange={(d) => f.onChange(d)} format={DATE_FORMAT}
                                            disabledDate={(d) => d.isAfter(dayjs(), "day")} style={{ width: "100%" }} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={form.control} name="amount" label={t("advance.amount")} required
                           help={mode === "grant" ? t("advance.amount.help") : undefined}>
                        {(f) => <MoneyInput id="amount" value={f.value} onChange={f.onChange} onBlur={f.onBlur} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={form.control} name="label" label={t("advance.label")}>
                        {(f) => <Input {...f} id="label" maxLength={200} />}
                    </Field>
                </Col>
            </Row>
        </FormDrawer>
    );
}
