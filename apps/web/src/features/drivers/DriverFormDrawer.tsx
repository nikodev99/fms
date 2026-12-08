import { useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import dayjs, { type Dayjs } from "dayjs";
import { App, Col, DatePicker, Input, Row, Select, Switch } from "antd";
import { useSaveDriver } from "./api";
import { DRIVER_STATUSES, MARITAL_STATUSES, PAY_SCHEMES, type Driver, type DriverRequest } from "./types";
import { Field } from "@/components/Field";
import { IntegerInput, MoneyInput, PercentInput } from "@/components/inputs";
import { FormDrawer } from "@/components/fleet/FormDrawer";
import { useModuleAccess } from "@/components/fleet/access";
import { ApiError } from "@/lib/api.ts";
import { applyServerErrors } from "@/lib/forms.ts";
import { API_DATE_FORMAT, DATE_FORMAT } from "@/lib/format.ts";
import { t } from "@/i18n/t.ts";

const required = t("validation.required");
const filled = (v: string) => v.trim().length > 0;

/** Comfort checks only; the rules are the shared DriverRules, run by the server (422 mapped onto the fields). */
const schema = z.object({
    lastName: z.string().refine(filled, required),
    firstName: z.string().refine(filled, required),
    phone: z.string().refine(filled, required),
    address: z.string(),
    idNumber: z.string(),
    hireDate: z.custom<Dayjs | null>(),
    status: z.enum(DRIVER_STATUSES),
    payScheme: z.enum(PAY_SCHEMES),
    fixedSalary: z.number().nullable(),
    commissionRate: z.number().nullable(),
    dailyTarget: z.number().nullable(),
    depositAgreed: z.number().nullable(),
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

function toValues(d: Driver | null): Values {
    return {
        lastName: d?.lastName ?? "",
        firstName: d?.firstName ?? "",
        phone: d?.phone ?? "",
        address: d?.address ?? "",
        idNumber: d?.idNumber ?? "",
        hireDate: d?.hireDate ? dayjs(d.hireDate) : null,
        status: d?.status ?? "ACTIVE",
        payScheme: d?.payScheme ?? "PERCENTAGE",
        fixedSalary: d?.fixedSalary ?? null,
        commissionRate: d?.commissionRate ?? null,
        dailyTarget: d?.dailyTarget ?? null,
        depositAgreed: d?.depositAgreed ?? null,
        cnssSubject: d?.cnssSubject ?? false,
        cnssNumber: d?.cnssNumber ?? "",
        itsSubject: d?.itsSubject ?? true,
        maritalStatus: d?.maritalStatus ?? null,
        dependentChildren: d?.dependentChildren ?? null,
        notes: d?.notes ?? "",
    };
}

const text = (v: string) => (v.trim() === "" ? null : v);

function toRequest(v: Valid, version: number | undefined): DriverRequest {
    return {
        version,
        lastName: v.lastName,
        firstName: v.firstName,
        phone: v.phone,
        address: text(v.address),
        idNumber: text(v.idNumber),
        hireDate: v.hireDate ? v.hireDate.format(API_DATE_FORMAT) : null,
        status: v.status,
        payScheme: v.payScheme,
        fixedSalary: v.fixedSalary,
        commissionRate: v.commissionRate,
        dailyTarget: v.dailyTarget,
        depositAgreed: v.depositAgreed,
        cnssSubject: v.cnssSubject,
        cnssNumber: text(v.cnssNumber),
        itsSubject: v.itsSubject,
        maritalStatus: v.maritalStatus,
        dependentChildren: v.dependentChildren,
        notes: text(v.notes),
    };
}

interface Props {
    open: boolean;
    driver: Driver | null;
    onClose: () => void;
}

export function DriverFormDrawer({ open, driver, onClose }: Props) {
    const { message } = App.useApp();
    const save = useSaveDriver();
    const { editable } = useModuleAccess();
    const [errors, setErrors] = useState<string[]>([]);
    const form = useForm<Values, unknown, Valid>({ resolver: zodResolver(schema), defaultValues: toValues(driver) });
    const { control } = form;
    const scheme = form.watch("payScheme");
    const cnss = form.watch("cnssSubject");

    useEffect(() => {
        if (open) {
            form.reset(toValues(driver));
            setErrors([]);
        }
    }, [open, driver]);

    const submit = form.handleSubmit(async (values) => {
        setErrors([]);
        try {
            const saved = await save.mutateAsync({ id: driver?.id ?? null, request: toRequest(values, driver?.version) });
            void message.success(t(driver ? "driver.updated" : "driver.created", saved.displayName));
            onClose();
        } catch (error) {
            setErrors(error instanceof ApiError && error.code === "stale_data" ? [t("common.stale")]
                : applyServerErrors(error, form.setError, FIELDS));
        }
    });

    return (
        <FormDrawer
            title={driver ? t("driver.edit", driver.displayName) : t("driver.create")}
            open={open}
            onClose={onClose}
            onSubmit={() => void submit()}
            saving={save.isPending}
            errors={errors}
            readOnly={!editable}
            width={620}
        >
            <div className="fms-form-section">{t("driver.section.identity")}</div>
            <Row gutter={16}>
                <Col span={12}>
                    <Field control={control} name="lastName" label={t("driver.lastName")} required>
                        {(f) => <Input {...f} id="lastName" maxLength={60} autoFocus />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="firstName" label={t("driver.firstName")} required>
                        {(f) => <Input {...f} id="firstName" maxLength={60} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="phone" label={t("driver.phone")} help={t("driver.phone.help")} required>
                        {(f) => <Input {...f} id="phone" maxLength={30} placeholder={t("driver.phone.prompt")} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="idNumber" label={t("driver.idNumber")}>
                        {(f) => <Input {...f} id="idNumber" maxLength={40} />}
                    </Field>
                </Col>
                <Col span={24}>
                    <Field control={control} name="address" label={t("driver.address")}>
                        {(f) => <Input {...f} id="address" maxLength={200} />}
                    </Field>
                </Col>
            </Row>

            <div className="fms-form-section">{t("driver.section.employment")}</div>
            <Row gutter={16}>
                <Col span={12}>
                    <Field control={control} name="hireDate" label={t("driver.hireDate")}>
                        {(f) => (
                            <DatePicker id="hireDate" value={f.value ?? null} onChange={(d) => f.onChange(d)} format={DATE_FORMAT}
                                        placeholder={t("common.datePrompt")} disabledDate={(d) => d.isAfter(dayjs(), "day")} style={{ width: "100%" }} />
                        )}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="status" label={t("driver.status")} help={t("driver.status.help")} required>
                        {(f) => (
                            <Select id="status" value={f.value} onChange={f.onChange}
                                    options={DRIVER_STATUSES.map((s) => ({ value: s, label: t(`enum.DriverStatus.${s}`) }))} />
                        )}
                    </Field>
                </Col>
            </Row>

            <div className="fms-form-section">{t("driver.section.pay")}</div>
            <Row gutter={16}>
                <Col span={24}>
                    <Field control={control} name="payScheme" label={t("driver.payScheme")} required>
                        {(f) => (
                            <Select id="payScheme" value={f.value} onChange={f.onChange}
                                    options={PAY_SCHEMES.map((s) => ({ value: s, label: t(`enum.PayScheme.${s}`) }))} />
                        )}
                    </Field>
                </Col>
                {scheme !== "PERCENTAGE" && (
                    <Col span={12}>
                        <Field control={control} name="fixedSalary" label={t("driver.fixedSalary")} required>
                            {(f) => <MoneyInput id="fixedSalary" value={f.value} onChange={f.onChange} onBlur={f.onBlur} />}
                        </Field>
                    </Col>
                )}
                {scheme !== "FIXED" && (
                    <Col span={12}>
                        <Field control={control} name="commissionRate" label={t("driver.commissionRate")}
                               help={t("driver.commissionRate.help")} required>
                            {(f) => <PercentInput id="commissionRate" value={f.value} onChange={f.onChange} onBlur={f.onBlur} />}
                        </Field>
                    </Col>
                )}
                <Col span={12}>
                    <Field control={control} name="dailyTarget" label={t("driver.dailyTarget")} help={t("driver.dailyTarget.help")}>
                        {(f) => <MoneyInput id="dailyTarget" value={f.value} onChange={f.onChange} onBlur={f.onBlur} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="depositAgreed" label={t("driver.depositAgreed")} help={t("driver.depositAgreed.help")}>
                        {(f) => <MoneyInput id="depositAgreed" value={f.value} onChange={f.onChange} onBlur={f.onBlur} />}
                    </Field>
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
                        {(f) => <IntegerInput id="dependentChildren" value={f.value} onChange={f.onChange} max={30} />}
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
