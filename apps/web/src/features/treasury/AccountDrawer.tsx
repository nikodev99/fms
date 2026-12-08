import { useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import dayjs, { type Dayjs } from "dayjs";
import { App, Col, DatePicker, Input, Row, Select, Switch } from "antd";
import { useSaveAccount } from "./api";
import { ACCOUNT_TYPES, type Account, type AccountRequest, type AccountType } from "./types";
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
    name: z.string().trim().min(1, required),
    type: z.enum(ACCOUNT_TYPES),
    openingBalance: z.number().nullable().refine((v) => v !== null, required),
    openingDate: z.custom<Dayjs | null>().refine((v) => v !== null && v !== undefined, required),
    includedInConsolidated: z.boolean(),
    overdraftAllowed: z.boolean(),
    active: z.boolean(),
    notes: z.string(),
});

type Values = z.input<typeof schema>;
type Valid = z.output<typeof schema>;
const FIELDS = Object.keys(schema.shape);

/**
 * A treasury account (owner). The balance is never typed: opening balance + movements. Opening balance, opening date
 * and type are fixed once the account has movements; it is deactivated only with a zero balance.
 */
export function AccountDrawer({ open, account, defaultOpening, onClose }: {
    open: boolean;
    account: Account | null;
    /** Start date, proposed as the opening date of a new account. */
    defaultOpening: string | null;
    onClose: () => void;
}) {
    const { message } = App.useApp();
    const save = useSaveAccount();
    const { editable } = useModuleAccess("TREASURY_CONTROL");
    const [errors, setErrors] = useState<string[]>([]);
    const form = useForm<Values, unknown, Valid>({ resolver: zodResolver(schema) });
    const { control, watch } = form;
    const locked = account?.hasMovements ?? false;

    useEffect(() => {
        if (!open) {
            return;
        }
        setErrors([]);
        form.reset({
            name: account?.name ?? "",
            type: account?.type ?? "CASH",
            openingBalance: account?.openingBalance ?? 0,
            openingDate: account ? dayjs(account.openingDate) : defaultOpening ? dayjs(defaultOpening) : dayjs(),
            includedInConsolidated: account?.includedInConsolidated ?? true,
            overdraftAllowed: account?.overdraftAllowed ?? false,
            active: account?.active ?? true,
            notes: account?.notes ?? "",
        });
    }, [open, account]);

    const type = watch("type") as AccountType;
    const overdraftPossible = type === "BANK" || type === "OTHER";

    const submit = form.handleSubmit(async (v) => {
        setErrors([]);
        const request: AccountRequest = {
            version: account?.version,
            name: v.name,
            type: v.type,
            openingBalance: v.openingBalance,
            openingDate: v.openingDate ? v.openingDate.format(API_DATE_FORMAT) : null,
            includedInConsolidated: v.includedInConsolidated,
            overdraftAllowed: overdraftPossible && v.overdraftAllowed,
            active: v.active,
            notes: v.notes.trim() === "" ? null : v.notes,
        };
        try {
            const saved = await save.mutateAsync({ id: account?.id ?? null, request });
            void message.success(t(account ? "account.updated" : "account.created", saved.name));
            onClose();
        } catch (error) {
            setErrors(error instanceof ApiError && error.code === "stale_data" ? [t("common.stale")]
                : applyServerErrors(error, form.setError, FIELDS));
        }
    });

    return (
        <FormDrawer title={account ? t("account.edit", account.name) : t("account.create")} open={open} onClose={onClose}
                    onSubmit={() => void submit()} saving={save.isPending} errors={errors} readOnly={!editable}>
            <Row gutter={16}>
                <Col span={14}>
                    <Field control={control} name="name" label={t("account.name")} required>
                        {(f) => <Input {...f} id="name" maxLength={60} autoFocus />}
                    </Field>
                </Col>
                <Col span={10}>
                    <Field control={control} name="type" label={t("account.type")} help={locked ? t("account.typeLocked") : undefined} required>
                        {(f) => (
                            <Select id="type" value={f.value} onChange={f.onChange} disabled={locked}
                                    options={ACCOUNT_TYPES.map((x) => ({ value: x, label: t(`enum.AccountType.${x}`) }))} />
                        )}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="openingBalance" label={t("account.openingBalance")}
                           help={locked ? t("account.openingLocked.help") : t("account.openingBalance.help")} required>
                        {(f) => <MoneyInput id="openingBalance" value={f.value} onChange={f.onChange} onBlur={f.onBlur} disabled={locked} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="openingDate" label={t("account.openingDate")}
                           help={locked ? t("account.openingLocked.help") : t("account.openingDate.help")} required>
                        {(f) => (
                            <DatePicker id="openingDate" value={f.value ?? null} onChange={(d) => f.onChange(d)} format={DATE_FORMAT}
                                        disabled={locked} disabledDate={(d) => d.isAfter(dayjs(), "day")} style={{ width: "100%" }} />
                        )}
                    </Field>
                </Col>
                <Col span={24}>
                    <Field control={control} name="includedInConsolidated" help={t("account.consolidated.help")}>
                        {(f) => (
                            <span className="fms-switch-line">
                <Switch id="includedInConsolidated" checked={f.value} onChange={f.onChange} />
                <label htmlFor="includedInConsolidated">{t("account.consolidated")}</label>
              </span>
                        )}
                    </Field>
                </Col>
                <Col span={24}>
                    <Field control={control} name="overdraftAllowed" help={t("account.overdraft.help")}>
                        {(f) => (
                            <span className="fms-switch-line">
                <Switch id="overdraftAllowed" checked={overdraftPossible && f.value} onChange={f.onChange}
                        disabled={!overdraftPossible} />
                <label htmlFor="overdraftAllowed">{t("account.overdraft")}</label>
              </span>
                        )}
                    </Field>
                </Col>
                {account && (
                    <Col span={24}>
                        <Field control={control} name="active" help={t("account.active.help")}>
                            {(f) => (
                                <span className="fms-switch-line">
                  <Switch id="active" checked={f.value} onChange={f.onChange} />
                  <label htmlFor="active">{t("account.active")}</label>
                </span>
                            )}
                        </Field>
                    </Col>
                )}
                <Col span={24}>
                    <Field control={control} name="notes" label={t("account.notes")}>
                        {(f) => <Input.TextArea {...f} id="notes" rows={2} maxLength={500} showCount />}
                    </Field>
                </Col>
            </Row>
        </FormDrawer>
    );
}
