import { useEffect, useMemo, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import dayjs, { type Dayjs } from "dayjs";
import { App, Col, DatePicker, Input, Row, Select, Typography } from "antd";
import { useAccounts, useCreateTransfer } from "./api";
import type { TransferRequest } from "./types";
import { Field } from "@/components/Field";
import { MoneyInput } from "@/components/inputs";
import { FormDrawer } from "@/components/fleet/FormDrawer";
import { applyServerErrors } from "@/lib/forms";
import { API_DATE_FORMAT, DATE_FORMAT, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

const required = t("validation.required");

const schema = z.object({
    date: z.custom<Dayjs | null>().refine((v) => v !== null && v !== undefined, required),
    fromAccountId: z.number().nullable().refine((v) => v !== null, required),
    toAccountId: z.number().nullable().refine((v) => v !== null, required),
    amount: z.number().nullable().refine((v) => v !== null && v > 0, t("validation.positive")),
    fee: z.number().nullable(),
    label: z.string(),
    reference: z.string(),
}).refine((v) => v.fromAccountId === null || v.fromAccountId !== v.toAccountId,
    { path: ["toAccountId"], message: t("transfer.sameAccount") });

type Values = z.input<typeof schema>;
type Valid = z.output<typeof schema>;
const FIELDS = ["date", "fromAccountId", "toAccountId", "amount", "fee", "label", "reference"];

/** Internal transfer: outflow of the source account, inflow of the destination, the fee as a separate expense. */
export function TransferDrawer({ open, onClose }: { open: boolean; onClose: () => void }) {
    const { message } = App.useApp();
    const create = useCreateTransfer();
    const accounts = useAccounts();
    const [errors, setErrors] = useState<string[]>([]);
    const form = useForm<Values, unknown, Valid>({ resolver: zodResolver(schema) });
    const { control } = form;

    useEffect(() => {
        if (open) {
            setErrors([]);
            form.reset({ date: dayjs(), fromAccountId: null, toAccountId: null, amount: null, fee: null, label: "", reference: "" });
        }
    }, [open]);

    const options = useMemo(() => (accounts.data?.accounts ?? []).filter((a) => a.active).map((a) => ({
        value: a.id, label: `${a.name} · ${formatMoney(a.balance, a.currency)}`,
    })), [accounts.data]);

    const submit = form.handleSubmit(async (v) => {
        setErrors([]);
        const text = (s: string) => (s.trim() === "" ? null : s);
        const request: TransferRequest = {
            date: v.date ? v.date.format(API_DATE_FORMAT) : null,
            fromAccountId: v.fromAccountId,
            toAccountId: v.toAccountId,
            amount: v.amount,
            fee: v.fee,
            label: text(v.label),
            reference: text(v.reference),
        };
        try {
            const saved = await create.mutateAsync(request);
            void message.success(t("transfer.created", formatMoney(saved.amount, saved.currency), saved.fromAccountName,
                saved.toAccountName));
            onClose();
        } catch (error) {
            setErrors(applyServerErrors(error, form.setError, FIELDS));
        }
    });

    return (
        <FormDrawer title={t("transfer.create")} open={open} onClose={onClose} onSubmit={() => void submit()}
                    saving={create.isPending} errors={errors}>
            <Typography.Paragraph type="secondary">{t("transfer.create.subtitle")}</Typography.Paragraph>
            <Row gutter={16}>
                <Col span={12}>
                    <Field control={control} name="fromAccountId" label={t("transfer.from")} required>
                        {(f) => <Select id="fromAccountId" value={f.value ?? undefined} onChange={(x: number) => f.onChange(x)}
                                        options={options} loading={accounts.isPending} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="toAccountId" label={t("transfer.to")} required>
                        {(f) => <Select id="toAccountId" value={f.value ?? undefined} onChange={(x: number) => f.onChange(x)}
                                        options={options} loading={accounts.isPending} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="date" label={t("transfer.date")} required>
                        {(f) => <DatePicker id="date" value={f.value ?? null} onChange={(d) => f.onChange(d)} format={DATE_FORMAT}
                                            disabledDate={(d) => d.isAfter(dayjs(), "day")} style={{ width: "100%" }} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="amount" label={t("transfer.amount")} required>
                        {(f) => <MoneyInput id="amount" value={f.value} onChange={f.onChange} onBlur={f.onBlur} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="fee" label={t("transfer.fee")} help={t("transfer.fee.help")}>
                        {(f) => <MoneyInput id="fee" value={f.value} onChange={f.onChange} onBlur={f.onBlur} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="reference" label={t("transfer.reference")}>
                        {(f) => <Input {...f} id="reference" maxLength={60} />}
                    </Field>
                </Col>
                <Col span={24}>
                    <Field control={control} name="label" label={t("transfer.label")}>
                        {(f) => <Input {...f} id="label" maxLength={200} />}
                    </Field>
                </Col>
            </Row>
        </FormDrawer>
    );
}
