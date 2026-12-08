import { useEffect, useMemo, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import dayjs, { type Dayjs } from "dayjs";
import { Alert, App, Col, DatePicker, Input, Row, Select } from "antd";
import { useDrivers, useSaveAssignment } from "./api";
import { ASSIGNMENT_ROLES, type Assignment, type AssignmentRequest } from "./types";
import { useVehicles } from "../vehicles/api";
import { Field } from "@/components/Field";
import { MoneyInput } from "@/components/inputs";
import { FormDrawer } from "@/components/fleet/FormDrawer";
import { useModuleAccess } from "@/components/fleet/access";
import { ApiError } from "@/lib/api";
import { applyServerErrors } from "@/lib/forms";
import { API_DATE_FORMAT, DATE_FORMAT } from "@/lib/format";
import { t } from "@/i18n/t";

const required = t("validation.required");

const schema = z.object({
    driverId: z.number().nullable().refine((v) => v !== null, required),
    vehicleId: z.number().nullable().refine((v) => v !== null, required),
    role: z.enum(ASSIGNMENT_ROLES),
    startDate: z.custom<Dayjs | null>().refine((v) => v !== null && v !== undefined, required),
    endDate: z.custom<Dayjs | null>(),
    expectedDaily: z.number().nullable(),
    notes: z.string(),
});

type Values = z.input<typeof schema>;
type Valid = z.output<typeof schema>;
const FIELDS = Object.keys(schema.shape);

interface Props {
    open: boolean;
    /** null = new assignment */
    assignment: Assignment | null;
    /** New assignment from a driver's or a vehicle's screen: that party is preset. */
    preset?: { driverId?: number; vehicleId?: number };
    onClose: () => void;
}

/**
 * New assignment, or the end date / expected amount / notes of an existing one (driver, vehicle and role are fixed:
 * end it and create another one to change them, like the desktop).
 */
export function AssignmentDrawer({ open, assignment, preset, onClose }: Props) {
    const { message } = App.useApp();
    const save = useSaveAssignment();
    const drivers = useDrivers();
    const vehicles = useVehicles({});
    const { editable } = useModuleAccess();
    const [errors, setErrors] = useState<string[]>([]);
    const form = useForm<Values, unknown, Valid>({ resolver: zodResolver(schema) });
    const { control } = form;
    const editing = assignment !== null;
    const driverId = form.watch("driverId");

    useEffect(() => {
        if (!open) {
            return;
        }
        setErrors([]);
        form.reset({
            driverId: assignment?.driverId ?? preset?.driverId ?? null,
            vehicleId: assignment?.vehicleId ?? preset?.vehicleId ?? null,
            role: assignment?.role ?? "PRIMARY",
            startDate: assignment ? dayjs(assignment.startDate) : dayjs(),
            endDate: assignment?.endDate ? dayjs(assignment.endDate) : null,
            expectedDaily: assignment?.expectedDaily ?? null,
            notes: assignment?.notes ?? "",
        });
    }, [open, assignment]);

    // A new assignment proposes the driver's usual daily collection (the amount of the assignment is what counts).
    useEffect(() => {
        if (open && !editing && driverId !== null && form.getValues("expectedDaily") === null) {
            const target = drivers.data?.find((d) => d.id === driverId)?.dailyTarget ?? null;
            if (target !== null) {
                form.setValue("expectedDaily", target);
            }
        }
    }, [driverId]);

    const driverOptions = useMemo(
        () => (drivers.data ?? [])
            .filter((d) => editing || d.status === "ACTIVE" || d.id === preset?.driverId)
            .map((d) => ({ value: d.id, label: d.displayName })),
        [drivers.data, editing],
    );
    const vehicleOptions = useMemo(
        () => (vehicles.data ?? [])
            .filter((v) => editing || (v.status !== "SOLD" && v.status !== "INACTIVE"))
            .map((v) => ({ value: v.id, label: `${v.registration} · ${v.make} ${v.model}` })),
        [vehicles.data, editing],
    );

    const submit = form.handleSubmit(async (v) => {
        setErrors([]);
        const request: AssignmentRequest = {
            version: assignment?.version,
            driverId: v.driverId,
            vehicleId: v.vehicleId,
            role: v.role,
            startDate: v.startDate ? v.startDate.format(API_DATE_FORMAT) : null,
            endDate: v.endDate ? v.endDate.format(API_DATE_FORMAT) : null,
            expectedDaily: v.expectedDaily,
            notes: v.notes.trim() === "" ? null : v.notes,
        };
        try {
            const saved = await save.mutateAsync({ id: assignment?.id ?? null, request });
            void message.success(t(editing ? "assignment.updated" : "assignment.created", saved.driverName));
            onClose();
        } catch (error) {
            setErrors(error instanceof ApiError && error.code === "stale_data" ? [t("common.stale")]
                : applyServerErrors(error, form.setError, FIELDS));
        }
    });

    return (
        <FormDrawer
            title={editing ? t("assignment.edit") : t("assignment.create")}
            open={open}
            onClose={onClose}
            onSubmit={() => void submit()}
            saving={save.isPending}
            errors={errors}
            readOnly={!editable}
        >
            {editing && <Alert type="info" showIcon style={{ marginBottom: 16 }} title={t("assignment.edit.subtitle")} />}
            <Row gutter={16}>
                <Col span={12}>
                    <Field control={control} name="driverId" label={t("assignment.driver")} required>
                        {(f) => (
                            <Select id="driverId" showSearch optionFilterProp="label" value={f.value ?? undefined}
                                    onChange={(v: number) => f.onChange(v)} options={driverOptions} disabled={editing}
                                    loading={drivers.isPending} />
                        )}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="vehicleId" label={t("assignment.vehicle")} required>
                        {(f) => (
                            <Select id="vehicleId" showSearch optionFilterProp="label" value={f.value ?? undefined}
                                    onChange={(v: number) => f.onChange(v)} options={vehicleOptions} disabled={editing}
                                    loading={vehicles.isPending} />
                        )}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="role" label={t("assignment.role")} help={t("assignment.role.help")} required>
                        {(f) => (
                            <Select id="role" value={f.value} onChange={f.onChange} disabled={editing}
                                    options={ASSIGNMENT_ROLES.map((r) => ({ value: r, label: t(`enum.AssignmentRole.${r}`) }))} />
                        )}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="expectedDaily" label={t("assignment.expectedDaily")}
                           help={t("assignment.expectedDaily.help")}>
                        {(f) => <MoneyInput id="expectedDaily" value={f.value} onChange={f.onChange} onBlur={f.onBlur} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="startDate" label={t("assignment.startDate")} required>
                        {(f) => (
                            <DatePicker id="startDate" value={f.value ?? null} onChange={(d) => f.onChange(d)} format={DATE_FORMAT}
                                        placeholder={t("common.datePrompt")} style={{ width: "100%" }} />
                        )}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="endDate" label={t("assignment.endDate")} help={t("assignment.endDate.help")}>
                        {(f) => (
                            <DatePicker id="endDate" value={f.value ?? null} onChange={(d) => f.onChange(d)} format={DATE_FORMAT}
                                        placeholder={t("assignment.endDate.none")} style={{ width: "100%" }} />
                        )}
                    </Field>
                </Col>
                <Col span={24}>
                    <Field control={control} name="notes" label={t("assignment.notes")}>
                        {(f) => <Input.TextArea {...f} id="notes" rows={2} maxLength={500} showCount />}
                    </Field>
                </Col>
            </Row>
        </FormDrawer>
    );
}
