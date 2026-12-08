import { useEffect, useMemo, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import dayjs, { type Dayjs } from "dayjs";
import { Alert, App, Button, Col, DatePicker, Input, Modal, Row, Select } from "antd";
import { StopOutlined } from "@ant-design/icons";
import { useCancelEvent, useMaintenanceTypes, useSaveEvent } from "./api";
import type { MaintenanceEvent, MaintenanceEventRequest } from "./types";
import { useVehicles } from "../vehicles/api";
import { Field } from "@/components/Field";
import { IntegerInput, MoneyInput } from "@/components/inputs";
import { FormDrawer } from "@/components/fleet/FormDrawer";
import { useModuleAccess } from "@/components/fleet/access";
import { ApiError } from "@/lib/api";
import { applyServerErrors } from "@/lib/forms";
import { errorMessage } from "@/lib/errors";
import { API_DATE_FORMAT, DATE_FORMAT } from "@/lib/format";
import { t } from "@/i18n/t";
import {PaymentSection} from "@/features/maintenance/PaymentSection.tsx";

const required = t("validation.required");

const schema = z.object({
    vehicleId: z.number().nullable().refine((v) => v !== null, required),
    typeId: z.number().nullable().refine((v) => v !== null, required),
    date: z.custom<Dayjs | null>().refine((v) => v !== null && v !== undefined, required),
    mileage: z.number().nullable(),
    cost: z.number().nullable().refine((v) => v !== null, required),
    supplier: z.string(),
    description: z.string(),
    notes: z.string(),
});

type Values = z.input<typeof schema>;
type Valid = z.output<typeof schema>;
const FIELDS = Object.keys(schema.shape);

interface Props {
    open: boolean;
    event: MaintenanceEvent | null;
    onClose: () => void;
}

/**
 * An intervention (service or repair, the nature comes from the type). Never deleted: "Cancel" keeps it with a reason
 * and stops counting it; a cancelled intervention is frozen. It is paid from here (treasury outflows linked to it); a
 * paid intervention is not cancelled and its cost never goes below what was paid.
 */
export function EventDrawer({ open, event, onClose }: Props) {
    const { message } = App.useApp();
    const save = useSaveEvent();
    const cancel = useCancelEvent();
    const vehicles = useVehicles({});
    const types = useMaintenanceTypes();
    const { editable } = useModuleAccess();
    const [errors, setErrors] = useState<string[]>([]);
    const [cancelOpen, setCancelOpen] = useState(false);
    const [reason, setReason] = useState("");
    const [cancelError, setCancelError] = useState<string | null>(null);
    const form = useForm<Values, unknown, Valid>({ resolver: zodResolver(schema) });
    const { control } = form;
    const cancelled = event?.status === "CANCELLED";

    useEffect(() => {
        if (!open) {
            return;
        }
        setErrors([]);
        form.reset({
            vehicleId: event?.vehicleId ?? null,
            typeId: event?.typeId ?? null,
            date: event ? dayjs(event.date) : dayjs(),
            mileage: event?.mileage ?? null,
            cost: event?.cost ?? null,
            supplier: event?.supplier ?? "",
            description: event?.description ?? "",
            notes: event?.notes ?? "",
        });
    }, [open, event]);

    const vehicleOptions = useMemo(() => (vehicles.data ?? [])
        .filter((v) => v.id === event?.vehicleId || (v.status !== "SOLD" && v.status !== "INACTIVE"))
        .map((v) => ({ value: v.id, label: `${v.registration} · ${v.make} ${v.model}` })), [vehicles.data, event]);
    const typeOptions = useMemo(() => (types.data ?? [])
        .filter((x) => x.active || x.id === event?.typeId)
        .map((x) => ({ value: x.id, label: `${x.name} (${t(`enum.MaintenanceKind.${x.kind}`)})` })), [types.data, event]);

    const submit = form.handleSubmit(async (v) => {
        setErrors([]);
        const text = (s: string) => (s.trim() === "" ? null : s);
        const request: MaintenanceEventRequest = {
            version: event?.version,
            vehicleId: v.vehicleId,
            typeId: v.typeId,
            date: v.date ? v.date.format(API_DATE_FORMAT) : null,
            mileage: v.mileage,
            cost: v.cost,
            supplier: text(v.supplier),
            description: text(v.description),
            notes: text(v.notes),
        };
        try {
            const saved = await save.mutateAsync({ id: event?.id ?? null, request });
            void message.success(t(event ? "event.updated" : "event.created", saved.registration));
            onClose();
        } catch (error) {
            setErrors(error instanceof ApiError && error.code === "stale_data" ? [t("common.stale")]
                : applyServerErrors(error, form.setError, FIELDS));
        }
    });

    const confirmCancel = async () => {
        if (!event) {
            return;
        }
        setCancelError(null);
        try {
            await cancel.mutateAsync({ id: event.id, version: event.version, reason });
            void message.success(t("event.cancelled"));
            setCancelOpen(false);
            onClose();
        } catch (error) {
            const fieldError = error instanceof ApiError ? error.fieldErrors[0] : undefined;
            setCancelError(fieldError ? t(fieldError.messageKey, ...fieldError.args) : errorMessage(error));
        }
    };

    return (
        <>
            <FormDrawer
                title={event ? t("event.edit") : t("event.create")}
                open={open}
                onClose={onClose}
                onSubmit={() => void submit()}
                saving={save.isPending}
                errors={errors}
                readOnly={!editable || cancelled}
                after={event && !cancelled && <PaymentSection event={event} />}
                actions={event && editable && !cancelled && event.paid === 0 && (
                    <Button danger icon={<StopOutlined />} onClick={() => { setReason(""); setCancelError(null); setCancelOpen(true); }}>
                        {t("event.cancel")}
                    </Button>
                )}
            >
                {cancelled && (
                    <Alert type="warning" showIcon style={{ marginBottom: 16 }}
                           title={t("event.cancelledBanner", event?.cancelReason ?? "")} />
                )}
                <div className="fms-form-section">{t("event.section.what")}</div>
                <Row gutter={16}>
                    <Col span={12}>
                        <Field control={control} name="vehicleId" label={t("event.vehicle")} required>
                            {(f) => (
                                <Select id="vehicleId" showSearch={{optionFilterProp: "label"}} value={f.value ?? undefined}
                                        onChange={(v: number) => f.onChange(v)} options={vehicleOptions} disabled={event !== null}
                                        loading={vehicles.isPending} />
                            )}
                        </Field>
                    </Col>
                    <Col span={12}>
                        <Field control={control} name="typeId" label={t("event.type")} help={t("event.type.help")} required>
                            {(f) => (
                                <Select id="typeId" showSearch={{optionFilterProp: "label"}} value={f.value ?? undefined}
                                        onChange={(v: number) => f.onChange(v)} options={typeOptions} loading={types.isPending} />
                            )}
                        </Field>
                    </Col>
                    <Col span={12}>
                        <Field control={control} name="date" label={t("event.date")} required>
                            {(f) => (
                                <DatePicker id="date" value={f.value ?? null} onChange={(d) => f.onChange(d)} format={DATE_FORMAT}
                                            placeholder={t("common.datePrompt")} disabledDate={(d) => d.isAfter(dayjs(), "day")} style={{ width: "100%" }} />
                            )}
                        </Field>
                    </Col>
                    <Col span={12}>
                        <Field control={control} name="mileage" label={t("event.mileage")} help={t("event.mileage.help")}>
                            {(f) => <IntegerInput id="mileage" value={f.value} onChange={f.onChange} unit="km" />}
                        </Field>
                    </Col>
                    <Col span={24}>
                        <Field control={control} name="description" label={t("event.description")}>
                            {(f) => <Input {...f} id="description" maxLength={200} />}
                        </Field>
                    </Col>
                </Row>
                <div className="fms-form-section">{t("event.section.cost")}</div>
                <Row gutter={16}>
                    <Col span={12}>
                        <Field control={control} name="cost" label={t("event.cost")} help={t("event.cost.saasHelp")} required>
                            {(f) => <MoneyInput id="cost" value={f.value} onChange={f.onChange} onBlur={f.onBlur} />}
                        </Field>
                    </Col>
                    <Col span={12}>
                        <Field control={control} name="supplier" label={t("event.supplier")}>
                            {(f) => <Input {...f} id="supplier" maxLength={100} />}
                        </Field>
                    </Col>
                    <Col span={24}>
                        <Field control={control} name="notes" label={t("event.notes")}>
                            {(f) => <Input.TextArea {...f} id="notes" rows={2} maxLength={1000} showCount />}
                        </Field>
                    </Col>
                </Row>
            </FormDrawer>
            <Modal
                open={cancelOpen}
                title={t("event.cancel.title")}
                okText={t("event.cancel")}
                okButtonProps={{ danger: true, loading: cancel.isPending, disabled: reason.trim() === "" }}
                cancelText={t("common.close")}
                onOk={() => void confirmCancel()}
                onCancel={() => setCancelOpen(false)}
            >
                <p>{t("event.cancel.text")}</p>
                <Input.TextArea value={reason} onChange={(e) => setReason(e.target.value)} rows={3} maxLength={300} showCount
                                placeholder={t("event.cancelReason")} autoFocus />
                {cancelError && <Alert type="error" showIcon style={{ marginTop: 12 }} title={cancelError} />}
            </Modal>
        </>
    );
}
