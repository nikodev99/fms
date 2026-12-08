import { useEffect, useMemo, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import dayjs, { type Dayjs } from "dayjs";
import { Alert, App, Button, Col, DatePicker, Input, Row, Select, Typography } from "antd";
import { RollbackOutlined } from "@ant-design/icons";
import { useCreditNote, useSaveCollection } from "./api";
import type { Collection, CollectionRequest } from "./types";
import { useAccounts } from "../treasury/api";
import { useAssignments, useDrivers } from "../drivers/api";
import { useVehicles } from "../vehicles/api";
import { Field } from "@/components/Field";
import { MoneyInput } from "@/components/inputs";
import { FormDrawer } from "@/components/fleet/FormDrawer";
import { useModuleAccess } from "@/components/fleet/access";
import { ReasonModal } from "@/components/finance/ReasonModal";
import { ApiError } from "@/lib/api";
import { applyServerErrors } from "@/lib/forms";
import { API_DATE_FORMAT, DATE_FORMAT, formatDate, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

const required = t("validation.required");

const schema = z.object({
    date: z.custom<Dayjs | null>().refine((v) => v !== null && v !== undefined, required),
    driverId: z.number().nullable().refine((v) => v !== null, required),
    vehicleId: z.number().nullable().refine((v) => v !== null, required),
    accountId: z.number().nullable().refine((v) => v !== null, required),
    amount: z.number().nullable().refine((v) => v !== null && v > 0, t("validation.positive")),
    reason: z.string(),
    notes: z.string(),
});

type Values = z.input<typeof schema>;
type Valid = z.output<typeof schema>;
const FIELDS = Object.keys(schema.shape);

/**
 * A collection: always attributed to the driver who paid and the vehicle concerned (proposed from his assignment of
 * the day). Today's collection can be changed with a reason until the daily point and the closing; otherwise a credit
 * note cancels it.
 */
export function CollectionDrawer({ open, collection, onClose }: {
    open: boolean;
    collection: Collection | null;
    onClose: () => void;
}) {
    const { message } = App.useApp();
    const save = useSaveCollection();
    const credit = useCreditNote();
    const { editable } = useModuleAccess("CASH");
    const accounts = useAccounts();
    const drivers = useDrivers({});
    const vehicles = useVehicles({});
    const [errors, setErrors] = useState<string[]>([]);
    const [crediting, setCrediting] = useState(false);
    const form = useForm<Values, unknown, Valid>({ resolver: zodResolver(schema) });
    const { control, watch, setValue } = form;
    const driverId = watch("driverId");
    const date = watch("date");
    const hasDriver = typeof driverId === "number";
    const assignments = useAssignments({ driverId: hasDriver ? driverId : undefined }, hasDriver);
    const isCreditNote = collection?.kind === "CREDIT_NOTE";
    const locked = collection !== null && collection.lockReason !== null;

    useEffect(() => {
        if (!open) return;
        setErrors([]);
        const cash = (accounts.data?.accounts ?? []).find((a) => a.type === "CASH" && a.active);
        form.reset({
            date: collection ? dayjs(collection.date) : dayjs(),
            driverId: collection?.driverId ?? null,
            vehicleId: collection?.vehicleId ?? null,
            accountId: collection?.accountId ?? cash?.id ?? null,
            amount: collection?.amount ?? null,
            reason: "",
            notes: collection?.notes ?? "",
        });
    }, [open, collection]);

    // The vehicle of the driver's assignment that day (primary first), as on the desktop; changeable.
    const proposed = useMemo(() => {
        if (!date || !assignments.data || !hasDriver) return null;
        const day = date.format(API_DATE_FORMAT);
        const active = assignments.data.filter((a) => a.driverId === driverId && a.startDate <= day
            && (a.endDate === null || a.endDate >= day));
        return active.find((a) => a.role === "PRIMARY") ?? active[0] ?? null;
    }, [assignments.data, date, driverId]);

    useEffect(() => {
        if (open && collection === null && proposed) {
            setValue("vehicleId", proposed.vehicleId);
        }
    }, [proposed?.id]);

    const driverOptions = useMemo(() => (drivers.data ?? [])
        .filter((d) => d.status !== "LEFT" || d.id === collection?.driverId)
        .map((d) => ({ value: d.id, label: `${d.lastName} ${d.firstName}` })), [drivers.data, collection]);
    const vehicleOptions = useMemo(() => (vehicles.data ?? [])
        .filter((v) => v.id === collection?.vehicleId || (v.status !== "SOLD" && v.status !== "INACTIVE"))
        .map((v) => ({ value: v.id, label: `${v.registration} · ${v.make} ${v.model}` })), [vehicles.data, collection]);
    const accountOptions = useMemo(() => (accounts.data?.accounts ?? [])
        .filter((a) => a.active || a.id === collection?.accountId)
        .map((a) => ({ value: a.id, label: a.name })), [accounts.data, collection]);

    const submit = form.handleSubmit(async (v) => {
        setErrors([]);
        const text = (s: string) => (s.trim() === "" ? null : s);
        if (collection && text(v.reason) === null) {
            form.setError("reason", { type: "server", message: t("collection.reasonRequired") });
            return;
        }
        const request: CollectionRequest = {
            version: collection?.version,
            date: v.date ? v.date.format(API_DATE_FORMAT) : null,
            driverId: v.driverId,
            vehicleId: v.vehicleId,
            accountId: v.accountId,
            amount: v.amount,
            reason: text(v.reason),
            notes: text(v.notes),
        };
        try {
            const saved = await save.mutateAsync({ id: collection?.id ?? null, request });
            void message.success(t(collection ? "collection.updated" : "collection.created",
                formatMoney(saved.amount, saved.currency), saved.driverName));
            onClose();
        } catch (error) {
            setErrors(error instanceof ApiError && error.code === "stale_data" ? [t("common.stale")]
                : applyServerErrors(error, form.setError, FIELDS));
        }
    });

    const title = !collection ? t("collection.create")
        : isCreditNote ? t("collection.detail.creditNote", formatDate(collection.date))
            : locked ? t("collection.detail", formatDate(collection.date)) : t("collection.edit");

    return (
        <>
            <FormDrawer title={title} open={open} onClose={onClose} onSubmit={() => void submit()} saving={save.isPending}
                        errors={errors} readOnly={!editable || locked}
                        actions={collection && editable && !isCreditNote && collection.status === "VALID" && (
                            <Button danger icon={<RollbackOutlined />} onClick={() => setCrediting(true)}>{t("collection.creditNote")}</Button>
                        )}>
                {collection && locked && collection.lockReason && (
                    <Alert type="info" showIcon style={{ marginBottom: 16 }} title={t(collection.lockReason)} />
                )}
                {collection && !locked && <Typography.Paragraph type="secondary">{t("collection.edit.subtitle")}</Typography.Paragraph>}
                <Row gutter={16}>
                    <Col span={12}>
                        <Field control={control} name="driverId" label={t("collection.driver")} required>
                            {(f) => <Select id="driverId" showSearch optionFilterProp="label" value={f.value ?? undefined}
                                            onChange={(x: number) => f.onChange(x)} options={driverOptions} loading={drivers.isPending} autoFocus={!collection} />}
                        </Field>
                    </Col>
                    <Col span={12}>
                        <Field control={control} name="date" label={t("collection.date")}
                               help={collection ? t("collection.dateLocked") : undefined} required>
                            {(f) => <DatePicker id="date" value={f.value ?? null} onChange={(d) => f.onChange(d)} format={DATE_FORMAT}
                                                disabled={collection !== null} disabledDate={(d) => d.isAfter(dayjs(), "day")} style={{ width: "100%" }} />}
                        </Field>
                    </Col>
                    <Col span={12}>
                        <Field control={control} name="vehicleId" label={t("collection.vehicle")} help={t("collection.vehicle.help")} required>
                            {(f) => <Select id="vehicleId" showSearch optionFilterProp="label" value={f.value ?? undefined}
                                            onChange={(x: number) => f.onChange(x)} options={vehicleOptions} loading={vehicles.isPending} />}
                        </Field>
                    </Col>
                    <Col span={12}>
                        <Field control={control} name="accountId" label={t("collection.account")} required>
                            {(f) => <Select id="accountId" value={f.value ?? undefined} onChange={(x: number) => f.onChange(x)}
                                            options={accountOptions} loading={accounts.isPending} />}
                        </Field>
                    </Col>
                    <Col span={12}>
                        <Field control={control} name="amount" label={t("collection.amount")}
                               help={proposed && !collection ? (proposed.expectedDaily
                                   ? t("collection.expected", formatMoney(proposed.expectedDaily, accounts.data?.currency ?? "XAF"))
                                   : t("collection.expected.none")) : undefined} required>
                            {(f) => <MoneyInput id="amount" value={f.value} onChange={f.onChange} onBlur={f.onBlur} />}
                        </Field>
                    </Col>
                    {collection && !locked && (
                        <Col span={24}>
                            <Field control={control} name="reason" label={t("collection.editReason")} help={t("collection.editReason.help")} required>
                                {(f) => <Input {...f} id="reason" maxLength={300} />}
                            </Field>
                        </Col>
                    )}
                    {collection?.reason && (locked || isCreditNote) && (
                        <Col span={24}>
                            <Typography.Paragraph type="secondary">{t("collection.reason.shown", collection.reason)}</Typography.Paragraph>
                        </Col>
                    )}
                    <Col span={24}>
                        <Field control={control} name="notes" label={t("collection.notes")}>
                            {(f) => <Input.TextArea {...f} id="notes" rows={2} maxLength={500} showCount />}
                        </Field>
                    </Col>
                </Row>
            </FormDrawer>
            <ReasonModal open={crediting} title={t("collection.creditNote.title")}
                         text={collection ? t("collection.creditNote.text", collection.driverName,
                             formatMoney(collection.amount, collection.currency), formatDate(collection.date)) : ""}
                         okText={t("collection.creditNote")} onClose={() => setCrediting(false)}
                         onSubmit={async (reason) => {
                             await credit.mutateAsync({ id: collection!.id, reason });
                             void message.success(t("collection.creditNote.done"));
                             onClose();
                         }} />
        </>
    );
}
