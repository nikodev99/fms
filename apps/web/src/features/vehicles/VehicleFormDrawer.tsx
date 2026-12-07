import { useEffect, useMemo, useState, type ReactNode } from "react";
import { Controller, useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import dayjs, { type Dayjs } from "dayjs";
import { Alert, App, Button, Col, DatePicker, Drawer, Form, Input, InputNumber, Row, Select, Space } from "antd";
import { useSaveVehicle, useVehicleCategories } from "./api";
import { ACQUISITION_METHODS, VEHICLE_STATUSES, type Vehicle, type VehicleRequest } from "./types";
import { ApiError } from "@/lib/api.ts";
import { errorMessage } from "@/lib/errors.ts";
import { API_DATE_FORMAT, DATE_FORMAT } from "@/lib/format.ts";
import { t } from "@/i18n/t.ts";
import { PlanLock, useFeature } from "../settings/access";
import { useSettingsForm, type FleetPreferencesForm } from "../settings/api";

const required = t("validation.required");
const isFilled = (v: string) => v.trim().length > 0;

/**
 * Client-side checks are only for comfort (required fields, no negative numbers). The authoritative rules are the
 * shared domain's VehicleRules, run by the server; its 422 errors are mapped back onto the fields below.
 */
const schema = z.object({
    registration: z.string().refine(isFilled, required),
    make: z.string().refine(isFilled, required),
    model: z.string().refine(isFilled, required),
    categoryId: z.number().nullable().refine((v) => v !== null, required),
    status: z.enum(VEHICLE_STATUSES),
    acquisitionDate: z.custom<Dayjs | null>(),
    serviceDate: z.custom<Dayjs | null>().refine((v) => v !== null && v !== undefined, required),
    acquisitionMethod: z.enum(ACQUISITION_METHODS).nullable(),
    purchasePrice: z.number().int().min(0, t("validation.notNegative")).nullable(),
    currentMileage: z.number().int().min(0, t("validation.notNegative")).nullable(),
    repairThreshold: z.number().int().min(0, t("validation.notNegative")).nullable(),
    notes: z.string(),
});

/** What the inputs hold (nullable while typing) vs. what a valid submit yields (required fields narrowed). */
type FormValues = z.input<typeof schema>;
type ValidValues = z.output<typeof schema>;
type FieldName = keyof FormValues;
const FIELD_NAMES = Object.keys(schema.shape) as FieldName[];

/** @param vehicle
 @param defaultThreshold proposed on a NEW vehicle (Settings › Fleet), when the plan includes repair thresholds */
function toFormValues(vehicle: Vehicle | null, defaultThreshold: number | null = null): FormValues {
    return {
        registration: vehicle?.registration ?? "",
        make: vehicle?.make ?? "",
        model: vehicle?.model ?? "",
        categoryId: vehicle?.categoryId ?? null,
        status: vehicle?.status ?? "ACTIVE",
        acquisitionDate: vehicle?.acquisitionDate ? dayjs(vehicle.acquisitionDate) : null,
        serviceDate: vehicle?.serviceDate ? dayjs(vehicle.serviceDate) : null,
        acquisitionMethod: vehicle?.acquisitionMethod ?? null,
        purchasePrice: vehicle?.purchasePrice ?? null,
        currentMileage: vehicle?.currentMileage ?? null,
        repairThreshold: vehicle ? vehicle.repairThreshold : defaultThreshold,
        notes: vehicle?.notes ?? "",
    };
}

function toRequest(values: ValidValues, version: number | undefined): VehicleRequest {
    const text = (v: string) => (v.trim() === "" ? null : v);
    return {
        version,
        registration: text(values.registration),
        make: text(values.make),
        model: text(values.model),
        categoryId: values.categoryId,
        status: values.status,
        acquisitionDate: values.acquisitionDate ? values.acquisitionDate.format(API_DATE_FORMAT) : null,
        serviceDate: values.serviceDate ? values.serviceDate.format(API_DATE_FORMAT) : null,
        acquisitionMethod: values.acquisitionMethod,
        purchasePrice: values.purchasePrice,
        currentMileage: values.currentMileage,
        repairThreshold: values.repairThreshold,
        notes: text(values.notes),
    };
}

const integerFormatter = (value: number | string | undefined) =>
    value === undefined || value === "" ? "" : new Intl.NumberFormat("fr-FR").format(Number(value));
const integerParser = (value: string | undefined) => {
    const digits = (value ?? "").replace(/\D/g, "");
    return digits === "" ? (null as unknown as number) : Number(digits);
};

function currencyLabel(code: string): string {
    return code === "XAF" ? "FCFA" : code;
}

interface Props {
    open: boolean;
    /** null = create */
    vehicle: Vehicle | null;
    onClose: () => void;
}

export function VehicleFormDrawer({ open, vehicle, onClose }: Props) {
    const { message } = App.useApp();
    const categories = useVehicleCategories();
    const save = useSaveVehicle();
    // Repair threshold = Standard: shown with a lock and left unchanged when the plan does not include it.
    const threshold = useFeature("repair_threshold");
    const fleetDefaults = useSettingsForm<FleetPreferencesForm>("fleet");
    const [globalErrors, setGlobalErrors] = useState<string[]>([]);
    const {
        control,
        handleSubmit,
        reset,
        setError,
        formState: { errors },
    } = useForm<FormValues, unknown, ValidValues>({ resolver: zodResolver(schema), defaultValues: toFormValues(vehicle) });

    useEffect(() => {
        if (open) {
            reset(toFormValues(vehicle, threshold.entitled ? fleetDefaults.data?.defaultRepairThreshold ?? null : null));
            setGlobalErrors([]);
            save.reset();
        }
    }, [open, vehicle]);

    // Active categories, plus the vehicle's current one if it has since been deactivated (still valid for it).
    const categoryOptions = useMemo(
        () =>
            (categories.data ?? [])
                .filter((c) => c.active || c.id === vehicle?.categoryId)
                .map((c) => ({ value: c.id, label: c.active ? c.name : `${c.name} (désactivée)` })),
        [categories.data, vehicle?.categoryId],
    );

    const currency = currencyLabel(vehicle?.currency ?? "XAF");

    const onSubmit = handleSubmit(async (values) => {
        setGlobalErrors([]);
        try {
            const saved = await save.mutateAsync({ id: vehicle?.id ?? null, request: toRequest(values, vehicle?.version) });
            void message.success(t(vehicle ? "vehicle.updated" : "vehicle.created", saved.registration));
            onClose();
        } catch (error) {
            if (error instanceof ApiError && error.code === "validation_failed") {
                const global: string[] = [];
                for (const fe of error.fieldErrors) {
                    const text = t(fe.messageKey, ...fe.args);
                    if (FIELD_NAMES.includes(fe.field as FieldName)) {
                        setError(fe.field as FieldName, { type: "server", message: text });
                    } else {
                        global.push(text);
                    }
                }
                setGlobalErrors(global);
            } else if (error instanceof ApiError && error.code === "stale_data") {
                setGlobalErrors([t("vehicle.stale")]);
            } else {
                setGlobalErrors([errorMessage(error)]);
            }
        }
    });

    const field = (name: FieldName, label: ReactNode, render: () => ReactNode, help?: string) => (
        <Form.Item
            label={label}
            required={["registration", "make", "model", "categoryId", "serviceDate"].includes(name)}
            validateStatus={errors[name] ? "error" : undefined}
            help={errors[name]?.message ?? help}
        >
            {render()}
        </Form.Item>
    );

    return (
        <Drawer
            title={vehicle ? t("vehicle.edit", vehicle.registration) : t("vehicle.create")}
            open={open}
            onClose={onClose}
            size={560}
            destroyOnHidden
            footer={
                <Space style={{ display: "flex", justifyContent: "flex-end" }}>
                    <Button onClick={onClose}>{t("common.cancel")}</Button>
                    <Button type="primary" loading={save.isPending} onClick={() => void onSubmit()}>
                        {t("common.save")}
                    </Button>
                </Space>
            }
        >
            {globalErrors.length > 0 && (
                <Alert type="error" showIcon style={{ marginBottom: 16 }} title={globalErrors.join(" ")} />
            )}

            <Form layout="vertical" onFinish={() => void onSubmit()} requiredMark>
                <div className="fms-form-section">{t("vehicle.section.identification")}</div>
                <Row gutter={16}>
                    <Col span={12}>
                        {field("registration", t("vehicle.registration"), () => (
                            <Controller
                                name="registration"
                                control={control}
                                render={({ field: f }) => (
                                    <Input {...f} placeholder={t("vehicle.registration.prompt")} maxLength={20} autoFocus />
                                )}
                            />
                        ))}
                    </Col>
                    <Col span={12}>
                        {field("categoryId", t("vehicle.category"), () => (
                            <Controller
                                name="categoryId"
                                control={control}
                                render={({ field: f }) => (
                                    <Select
                                        value={f.value ?? undefined}
                                        onChange={(v: number) => f.onChange(v)}
                                        onBlur={f.onBlur}
                                        options={categoryOptions}
                                        loading={categories.isPending}
                                    />
                                )}
                            />
                        ))}
                    </Col>
                    <Col span={12}>
                        {field("make", t("vehicle.make"), () => (
                            <Controller name="make" control={control} render={({ field: f }) => <Input {...f} maxLength={40} />} />
                        ))}
                    </Col>
                    <Col span={12}>
                        {field("model", t("vehicle.model"), () => (
                            <Controller name="model" control={control} render={({ field: f }) => <Input {...f} maxLength={40} />} />
                        ))}
                    </Col>
                    <Col span={12}>
                        {field("status", t("vehicle.status"), () => (
                            <Controller
                                name="status"
                                control={control}
                                render={({ field: f }) => (
                                    <Select
                                        value={f.value}
                                        onChange={f.onChange}
                                        onBlur={f.onBlur}
                                        options={VEHICLE_STATUSES.map((s) => ({ value: s, label: t(`enum.VehicleStatus.${s}`) }))}
                                    />
                                )}
                            />
                        ))}
                    </Col>
                </Row>

                <div className="fms-form-section">{t("vehicle.section.acquisition")}</div>
                <Row gutter={16}>
                    <Col span={12}>
                        {field("acquisitionDate", t("vehicle.acquisitionDate"), () => (
                            <Controller
                                name="acquisitionDate"
                                control={control}
                                render={({ field: f }) => (
                                    <DatePicker
                                        value={f.value ?? null}
                                        onChange={(d) => f.onChange(d)}
                                        format={DATE_FORMAT}
                                        placeholder={t("common.datePrompt")}
                                        disabledDate={(d) => d.isAfter(dayjs(), "day")}
                                        style={{ width: "100%" }}
                                    />
                                )}
                            />
                        ))}
                    </Col>
                    <Col span={12}>
                        {field(
                            "serviceDate",
                            t("vehicle.serviceDate"),
                            () => (
                                <Controller
                                    name="serviceDate"
                                    control={control}
                                    render={({ field: f }) => (
                                        <DatePicker
                                            value={f.value ?? null}
                                            onChange={(d) => f.onChange(d)}
                                            format={DATE_FORMAT}
                                            placeholder={t("common.datePrompt")}
                                            style={{ width: "100%" }}
                                        />
                                    )}
                                />
                            ),
                            t("vehicle.serviceDate.help"),
                        )}
                    </Col>
                    <Col span={12}>
                        {field("acquisitionMethod", t("vehicle.acquisitionMethod"), () => (
                            <Controller
                                name="acquisitionMethod"
                                control={control}
                                render={({ field: f }) => (
                                    <Select
                                        allowClear
                                        value={f.value ?? undefined}
                                        onChange={(v) => f.onChange(v ?? null)}
                                        options={ACQUISITION_METHODS.map((m) => ({ value: m, label: t(`enum.AcquisitionMethod.${m}`) }))}
                                    />
                                )}
                            />
                        ))}
                    </Col>
                    <Col span={12}>
                        {field("purchasePrice", t("vehicle.purchasePrice"), () => (
                            <Controller
                                name="purchasePrice"
                                control={control}
                                render={({ field: f }) => (
                                    <InputNumber<number>
                                        value={f.value}
                                        onChange={(v) => f.onChange(v ?? null)}
                                        min={0}
                                        precision={0}
                                        formatter={integerFormatter}
                                        parser={integerParser}
                                        suffix={currency}
                                        style={{ width: "100%" }}
                                    />
                                )}
                            />
                        ))}
                    </Col>
                </Row>

                <div className="fms-form-section">{t("vehicle.section.follow")}</div>
                <Row gutter={16}>
                    <Col span={12}>
                        {field("currentMileage", t("vehicle.currentMileage"), () => (
                            <Controller
                                name="currentMileage"
                                control={control}
                                render={({ field: f }) => (
                                    <InputNumber<number>
                                        value={f.value}
                                        onChange={(v) => f.onChange(v ?? null)}
                                        min={0}
                                        precision={0}
                                        formatter={integerFormatter}
                                        parser={integerParser}
                                        suffix="km"
                                        style={{ width: "100%" }}
                                    />
                                )}
                            />
                        ))}
                    </Col>
                    <Col span={12}>
                        {field(
                            "repairThreshold",
                            <span className="fms-field-label">{t("vehicle.repairThreshold")}<PlanLock feature="repair_threshold" /></span>,
                            () => (
                                <Controller
                                    name="repairThreshold"
                                    control={control}
                                    render={({ field: f }) => (
                                        <InputNumber<number>
                                            value={f.value}
                                            onChange={(v) => f.onChange(v ?? null)}
                                            min={0}
                                            precision={0}
                                            formatter={integerFormatter}
                                            parser={integerParser}
                                            suffix={currency}
                                            disabled={!threshold.entitled}
                                            style={{ width: "100%" }}
                                        />
                                    )}
                                />
                            ),
                            t("vehicle.repairThreshold.help"),
                        )}
                    </Col>
                    <Col span={24}>
                        {field("notes", t("vehicle.notes"), () => (
                            <Controller
                                name="notes"
                                control={control}
                                render={({ field: f }) => <Input.TextArea {...f} rows={3} maxLength={1000} showCount />}
                            />
                        ))}
                    </Col>
                </Row>
                <button type="submit" hidden />
            </Form>
        </Drawer>
    );
}
