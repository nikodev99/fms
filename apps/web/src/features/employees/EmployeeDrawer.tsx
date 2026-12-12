import { useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import dayjs, { type Dayjs } from "dayjs";
import { Alert, App, Col, DatePicker, Input, Row, Select, Switch } from "antd";
import { useEmployeeMembers, useSaveEmployee } from "./api";
import { EMPLOYEE_STATUSES, type Employee, type EmployeeRequest } from "./types";
import { MARITAL_STATUSES } from "../drivers/types";
import { Field } from "@/components/Field";
import { IntegerInput, MoneyInput } from "@/components/inputs";
import { FormDrawer } from "@/components/fleet/FormDrawer";
import { useModuleAccess } from "@/components/fleet/access";
import { ApiError } from "@/lib/api";
import { applyServerErrors } from "@/lib/forms";
import { API_DATE_FORMAT, DATE_FORMAT } from "@/lib/format";
import { t } from "@/i18n/t";

const required = t("validation.required");
const filled = (v: string) => v.trim().length > 0;

/** Comfort checks only; the rules are the shared EmployeeRules, run by the server (422 mapped onto the fields). */
const schema = z.object({
    lastName: z.string().refine(filled, required),
    firstName: z.string(),
    jobTitle: z.string().refine(filled, required),
    phone: z.string(),
    userId: z.number().nullable(),
    hireDate: z.custom<Dayjs | null>().refine((v) => v !== null, required),
    endDate: z.custom<Dayjs | null>(),
    status: z.enum(EMPLOYEE_STATUSES),
    monthlySalary: z.number().nullable().refine((v) => v !== null, required),
    cnssSubject: z.boolean(),
    cnssNumber: z.string(),
    itsSubject: z.boolean(),
    maritalStatus: z.enum(MARITAL_STATUSES).nullable(),
    dependentChildren: z.number().nullable(),
    notes: z.string(),
});

type Values = z.input<typeof schema>;
type Valid = z.output<typeof schema>;
const FIELDS = Object.keys(schema.shape);

/** A new record for oneself (owner or accountant who is also paid): the link and the name are filled in. */
export interface SelfPreset {
    userId: number;
    fullName: string;
}

function toValues(e: Employee | null, preset: SelfPreset | null): Values {
    const [last, ...first] = (preset?.fullName ?? "").trim().split(/\s+/);
    return {
        lastName: e?.lastName ?? (preset ? (last ?? "").toUpperCase() : ""),
        firstName: e?.firstName ?? (preset ? first.join(" ") : ""),
        jobTitle: e?.jobTitle ?? "",
        phone: e?.phone ?? "",
        userId: e?.userId ?? preset?.userId ?? null,
        hireDate: e?.hireDate ? dayjs(e.hireDate) : null,
        endDate: e?.endDate ? dayjs(e.endDate) : null,
        status: e?.status ?? "ACTIVE",
        monthlySalary: e?.monthlySalary ?? null,
        cnssSubject: e?.cnssSubject ?? true,
        cnssNumber: e?.cnssNumber ?? "",
        itsSubject: e?.itsSubject ?? true,
        maritalStatus: e?.maritalStatus ?? null,
        dependentChildren: e?.dependentChildren ?? null,
        notes: e?.notes ?? "",
    };
}

const text = (v: string) => (v.trim() === "" ? null : v);
const day = (d: Dayjs | null) => (d ? d.format(API_DATE_FORMAT) : null);

function toRequest(v: Valid, version: number | undefined): EmployeeRequest {
    return {
        version,
        lastName: v.lastName,
        firstName: text(v.firstName),
        jobTitle: v.jobTitle,
        phone: text(v.phone),
        userId: v.userId,
        hireDate: day(v.hireDate),
        endDate: day(v.endDate),
        status: v.status,
        monthlySalary: v.monthlySalary,
        cnssSubject: v.cnssSubject,
        cnssNumber: v.cnssSubject ? text(v.cnssNumber) : null,
        itsSubject: v.itsSubject,
        maritalStatus: v.maritalStatus,
        dependentChildren: v.dependentChildren,
        notes: text(v.notes),
    };
}

interface Props {
    open: boolean;
    employee: Employee | null;
    preset?: SelfPreset | null;
    onClose: () => void;
}

/** An employee paid a monthly salary (accountant, cashier, the owner himself…), optionally linked to a member. */
export function EmployeeDrawer({ open, employee, preset = null, onClose }: Props) {
    const { message } = App.useApp();
    const save = useSaveEmployee();
    const { editable } = useModuleAccess("PAYROLL");
    const members = useEmployeeMembers(open);
    const [errors, setErrors] = useState<string[]>([]);
    const form = useForm<Values, unknown, Valid>({ resolver: zodResolver(schema), defaultValues: toValues(employee, preset) });
    const { control } = form;
    const cnss = form.watch("cnssSubject");
    const status = form.watch("status");

    useEffect(() => {
        if (open) {
            form.reset(toValues(employee, preset));
            setErrors([]);
        }
    }, [open, employee, preset]);

    const submit = form.handleSubmit(async (values) => {
        setErrors([]);
        try {
            const saved = await save.mutateAsync({ id: employee?.id ?? null, request: toRequest(values, employee?.version) });
            void message.success(t(employee ? "employee.updated" : "employee.created", saved.displayName));
            onClose();
        } catch (error) {
            setErrors(error instanceof ApiError && error.code === "stale_data" ? [t("common.stale")]
                : applyServerErrors(error, form.setError, FIELDS));
        }
    });

    const memberOptions = (members.data ?? []).map((m) => ({
        value: m.userId,
        label: `${m.fullName} · ${t(`enum.Role.${m.role}`)}${m.self ? ` (${t("employee.user.you")})` : ""}`,
        disabled: m.employeeId !== null && m.employeeId !== employee?.id,
    }));

    return (
        <FormDrawer
            title={employee ? t("employee.edit", employee.displayName) : t("employee.create")}
            open={open}
            onClose={onClose}
            onSubmit={() => void submit()}
            saving={save.isPending}
            errors={errors}
            readOnly={!editable}
            width={620}
        >
            <Alert type="info" showIcon style={{ marginBottom: 16 }} title={t("employee.intro")} />
            <div className="fms-form-section">{t("employee.section.identity")}</div>
            <Row gutter={16}>
                <Col span={12}>
                    <Field control={control} name="lastName" label={t("driver.lastName")} required>
                        {(f) => <Input {...f} id="lastName" maxLength={60} autoFocus />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="firstName" label={t("driver.firstName")}>
                        {(f) => <Input {...f} id="firstName" maxLength={60} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="jobTitle" label={t("employee.jobTitle")} help={t("employee.jobTitle.help")} required>
                        {(f) => <Input {...f} id="jobTitle" maxLength={60} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="phone" label={t("driver.phone")}>
                        {(f) => <Input {...f} id="phone" maxLength={30} placeholder={t("driver.phone.prompt")} />}
                    </Field>
                </Col>
                <Col span={24}>
                    <Field control={control} name="userId" label={t("employee.user")} help={t("employee.user.help")}>
                        {(f) => (
                            <Select id="userId" allowClear loading={members.isPending} value={f.value ?? undefined}
                                    onChange={(v) => f.onChange(v ?? null)} options={memberOptions} placeholder={t("employee.user.none")} />
                        )}
                    </Field>
                </Col>
            </Row>

            <div className="fms-form-section">{t("employee.section.employment")}</div>
            <Row gutter={16}>
                <Col span={12}>
                    <Field control={control} name="hireDate" label={t("driver.hireDate")} required>
                        {(f) => (
                            <DatePicker id="hireDate" value={f.value ?? null} onChange={(d) => f.onChange(d)} format={DATE_FORMAT}
                                        placeholder={t("common.datePrompt")} disabledDate={(d) => d.isAfter(dayjs(), "day")} style={{ width: "100%" }} />
                        )}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="monthlySalary" label={t("employee.monthlySalary")}
                           help={t("employee.monthlySalary.help")} required>
                        {(f) => <MoneyInput id="monthlySalary" value={f.value} onChange={f.onChange} onBlur={f.onBlur} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="status" label={t("driver.status")} required>
                        {(f) => (
                            <Select id="status" value={f.value} onChange={f.onChange}
                                    options={EMPLOYEE_STATUSES.map((s) => ({ value: s, label: t(`enum.EmployeeStatus.${s}`) }))} />
                        )}
                    </Field>
                </Col>
                <Col span={12}>
                    {(status === "INACTIVE" || employee?.endDate) && (
                        <Field control={control} name="endDate" label={t("employee.endDate")} help={t("employee.endDate.help")}>
                            {(f) => (
                                <DatePicker id="endDate" value={f.value ?? null} onChange={(d) => f.onChange(d)} format={DATE_FORMAT}
                                            placeholder={t("common.datePrompt")} style={{ width: "100%" }} />
                            )}
                        </Field>
                    )}
                </Col>
            </Row>

            <div className="fms-form-section">{t("driver.section.social")}</div>
            <Row gutter={16}>
                <Col span={12}>
                    <Field control={control} name="cnssSubject" label={t("driver.cnssSubject")} help={t("driver.cnssSubject.help")}>
                        {(f) => <Switch id="cnssSubject" checked={f.value} onChange={f.onChange} />}
                    </Field>
                </Col>
                <Col span={12}>
                    {cnss && (
                        <Field control={control} name="cnssNumber" label={t("driver.cnssNumber")}>
                            {(f) => <Input {...f} id="cnssNumber" maxLength={30} />}
                        </Field>
                    )}
                </Col>
                <Col span={24}>
                    <Field control={control} name="itsSubject" label={t("driver.itsSubject")} help={t("driver.itsSubject.help")}>
                        {(f) => <Switch id="itsSubject" checked={f.value} onChange={f.onChange} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="maritalStatus" label={t("driver.maritalStatus")} help={t("driver.maritalStatus.help")}>
                        {(f) => (
                            <Select id="maritalStatus" allowClear value={f.value ?? undefined} onChange={(v) => f.onChange(v ?? null)}
                                    options={MARITAL_STATUSES.map((s) => ({ value: s, label: t(`enum.MaritalStatus.${s}`) }))} />
                        )}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="dependentChildren" label={t("driver.children")}>
                        {(f) => <IntegerInput id="dependentChildren" value={f.value} onChange={f.onChange} max={20} />}
                    </Field>
                </Col>
                <Col span={24}>
                    <Field control={control} name="notes" label={t("driver.notes")}>
                        {(f) => <Input.TextArea {...f} id="notes" rows={3} maxLength={1000} showCount />}
                    </Field>
                </Col>
            </Row>
        </FormDrawer>
    );
}
