import { useEffect, useMemo, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import dayjs, { type Dayjs } from "dayjs";
import { App, Col, DatePicker, Input, Row, Select, Switch, Typography } from "antd";
import { useMaintenanceTypes, useSavePlan } from "./api";
import type { MaintenancePlan, MaintenancePlanRequest } from "./types";
import { useVehicles } from "../vehicles/api";
import { Field } from "@/components/Field";
import { IntegerInput } from "@/components/inputs";
import { FormDrawer } from "@/components/fleet/FormDrawer";
import { useModuleAccess } from "@/components/fleet/access";
import { ApiError } from "@/lib/api";
import { applyServerErrors } from "@/lib/forms";
import { API_DATE_FORMAT, DATE_FORMAT } from "@/lib/format";
import { t } from "@/i18n/t";

const required = t("validation.required");

const schema = z.object({
    vehicleId: z.number().nullable().refine((v) => v !== null, required),
    typeId: z.number().nullable().refine((v) => v !== null, required),
    intervalDays: z.number().nullable(),
    intervalKm: z.number().nullable(),
    lastDoneDate: z.custom<Dayjs | null>(),
    lastDoneKm: z.number().nullable(),
    active: z.boolean(),
    notes: z.string(),
});

type Values = z.input<typeof schema>;
type Valid = z.output<typeof schema>;
const FIELDS = Object.keys(schema.shape);

interface Props {
    open: boolean;
    plan: MaintenancePlan | null;
    onClose: () => void;
}

/** Periodic maintenance of a vehicle: every N days, N km, or both (the first reached wins). */
export function PlanDrawer({ open, plan, onClose }: Props) {
    const { message } = App.useApp();
    const save = useSavePlan();
    const vehicles = useVehicles({});
    const types = useMaintenanceTypes();
    const { editable } = useModuleAccess();
    const [errors, setErrors] = useState<string[]>([]);
    const form = useForm<Values, unknown, Valid>({ resolver: zodResolver(schema) });
    const { control } = form;
    const typeId = form.watch("typeId");

    useEffect(() => {
        if (!open) {
            return;
        }
        setErrors([]);
        form.reset({
            vehicleId: plan?.vehicleId ?? null,
            typeId: plan?.typeId ?? null,
            intervalDays: plan?.intervalDays ?? null,
            intervalKm: plan?.intervalKm ?? null,
            lastDoneDate: plan?.lastDoneDate ? dayjs(plan.lastDoneDate) : null,
            lastDoneKm: plan?.lastDoneKm ?? null,
            active: plan?.active ?? true,
            notes: plan?.notes ?? "",
        });
    }, [open, plan]);

    // A new plan takes the type's default intervals (Settings › Fleet), still editable.
    useEffect(() => {
        if (open && !plan && typeId !== null) {
            const type = types.data?.find((x) => x.id === typeId);
            if (type && form.getValues("intervalDays") === null && form.getValues("intervalKm") === null) {
                form.setValue("intervalDays", type.defaultIntervalDays);
                form.setValue("intervalKm", type.defaultIntervalKm);
            }
        }
    }, [typeId]);

    const vehicleOptions = useMemo(() => (vehicles.data ?? [])
        .filter((v) => v.id === plan?.vehicleId || (v.status !== "SOLD" && v.status !== "INACTIVE"))
        .map((v) => ({ value: v.id, label: `${v.registration} · ${v.make} ${v.model}` })), [vehicles.data, plan]);
    const typeOptions = useMemo(() => (types.data ?? [])
        .filter((x) => x.active || x.id === plan?.typeId)
        .map((x) => ({ value: x.id, label: `${x.name} (${t(`enum.MaintenanceKind.${x.kind}`)})` })), [types.data, plan]);

    const submit = form.handleSubmit(async (v) => {
        setErrors([]);
        const request: MaintenancePlanRequest = {
            version: plan?.version,
            vehicleId: v.vehicleId,
            typeId: v.typeId,
            intervalDays: v.intervalDays,
            intervalKm: v.intervalKm,
            lastDoneDate: v.lastDoneDate ? v.lastDoneDate.format(API_DATE_FORMAT) : null,
            lastDoneKm: v.lastDoneKm,
            active: v.active,
            notes: v.notes.trim() === "" ? null : v.notes,
        };
        try {
            const saved = await save.mutateAsync({ id: plan?.id ?? null, request });
            void message.success(t(plan ? "plan.updated" : "plan.created", saved.registration));
            onClose();
        } catch (error) {
            setErrors(error instanceof ApiError && error.code === "stale_data" ? [t("common.stale")]
                : applyServerErrors(error, form.setError, FIELDS));
        }
    });

    return (
        <FormDrawer
            title={plan ? t("plan.edit") : t("plan.create")}
            open={open}
            onClose={onClose}
            onSubmit={() => void submit()}
            saving={save.isPending}
            errors={errors}
            readOnly={!editable}
        >
            <Row gutter={16}>
                <Col span={12}>
                    <Field control={control} name="vehicleId" label={t("plan.vehicle")} required>
                        {(f) => (
                            <Select id="vehicleId" showSearch optionFilterProp="label" value={f.value ?? undefined}
                                    onChange={(v: number) => f.onChange(v)} options={vehicleOptions} loading={vehicles.isPending} />
                        )}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="typeId" label={t("plan.type")} required>
                        {(f) => (
                            <Select id="typeId" showSearch optionFilterProp="label" value={f.value ?? undefined}
                                    onChange={(v: number) => f.onChange(v)} options={typeOptions} loading={types.isPending} />
                        )}
                    </Field>
                </Col>
            </Row>
            <div className="fms-form-section">{t("plan.section.interval")}</div>
            <Row gutter={16}>
                <Col span={12}>
                    <Field control={control} name="intervalDays" label={t("plan.intervalDays")}>
                        {(f) => <IntegerInput id="intervalDays" value={f.value} onChange={f.onChange} min={1} unit={t("unit.days")} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="intervalKm" label={t("plan.intervalKm")}>
                        {(f) => <IntegerInput id="intervalKm" value={f.value} onChange={f.onChange} min={1} unit="km" />}
                    </Field>
                </Col>
            </Row>
            <Typography.Paragraph type="secondary">{t("plan.interval.help")}</Typography.Paragraph>
            <div className="fms-form-section">{t("plan.section.reference")}</div>
            <Row gutter={16}>
                <Col span={12}>
                    <Field control={control} name="lastDoneDate" label={t("plan.lastDoneDate")}>
                        {(f) => (
                            <DatePicker id="lastDoneDate" value={f.value ?? null} onChange={(d) => f.onChange(d)} format={DATE_FORMAT}
                                        placeholder={t("common.datePrompt")} disabledDate={(d) => d.isAfter(dayjs(), "day")} style={{ width: "100%" }} />
                        )}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="lastDoneKm" label={t("plan.lastDoneKm")}>
                        {(f) => <IntegerInput id="lastDoneKm" value={f.value} onChange={f.onChange} unit="km" />}
                    </Field>
                </Col>
            </Row>
            <Typography.Paragraph type="secondary">{t("plan.reference.help")}</Typography.Paragraph>
            <Row gutter={16}>
                <Col span={24}>
                    <Field control={control} name="active" label={t("plan.active")} help={t("plan.active.help")}>
                        {(f) => <Switch id="active" checked={f.value} onChange={f.onChange} />}
                    </Field>
                </Col>
                <Col span={24}>
                    <Field control={control} name="notes" label={t("plan.notes")}>
                        {(f) => <Input.TextArea {...f} id="notes" rows={2} maxLength={500} showCount />}
                    </Field>
                </Col>
            </Row>
        </FormDrawer>
    );
}
