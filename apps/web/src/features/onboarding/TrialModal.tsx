import { useEffect, useMemo, useState } from "react";
import { Alert, App, Checkbox, Form, Modal, Select, Switch, Typography } from "antd";
import { useQueryClient } from "@tanstack/react-query";
import dayjs from "dayjs";
import { billingApi, type BillingCycle, type BillingOptions, type PaymentMethod, type PlanView, MOBILE_MONEY } from "./api";
import { PaymentMethodField } from "./PaymentMethodField";
import { priceLabel } from "./planContent.ts";
import { ApiError } from "@/lib/api";
import { errorMessage } from "@/lib/errors";
import { t } from "@/i18n/t";

interface Props {
    open: boolean;
    options: BillingOptions;
    plans: PlanView[];
    onClose: () => void;
    onStarted: () => void;
}

/**
 * Starts the free trial and proposes automatic payment when it ends. Automatic payment is opt-in, with an explicit
 * consent naming the amount and the first debit date; it is offered only for priced plans.
 */
export function TrialModal({ open, options, plans, onClose, onStarted }: Props) {
    const { message } = App.useApp();
    const queryClient = useQueryClient();
    const trialEnd = dayjs().add(options.trial.days, "day");
    const priced = useMemo(() => plans.filter((p) => Object.keys(p.prices).length > 0), [plans]);

    const [autoRenew, setAutoRenew] = useState(false);
    const [plan, setPlan] = useState<string>(options.trial.plan);
    const [cycle, setCycle] = useState<BillingCycle | null>(null);
    const [method, setMethod] = useState<PaymentMethod | null>(options.paymentMethods[0] ?? null);
    const [phone, setPhone] = useState(options.defaultPayerPhone ?? "");
    const [consent, setConsent] = useState(false);
    const [busy, setBusy] = useState(false);
    const [errors, setErrors] = useState<Record<string, string>>({});
    const [global, setGlobal] = useState<string | null>(null);

    const selected = priced.find((p) => p.code === plan) ?? priced[0];
    const cycles = selected ? (Object.keys(selected.prices) as BillingCycle[]) : [];

    useEffect(() => {
        if (selected && (!cycle || !selected.prices[cycle])) {
            setCycle(cycles[0] ?? null);
        }
    }, [selected?.code]);

    useEffect(() => {
        if (open) {
            setErrors({});
            setGlobal(null);
            setConsent(false);
        }
    }, [open]);

    const amount = selected && cycle ? priceLabel(selected, cycle) : null;
    const canConfirm = !autoRenew || (consent && !!amount && !!method);

    const confirm = async () => {
        setBusy(true);
        setErrors({});
        setGlobal(null);
        try {
            await billingApi.startTrial(
                autoRenew && selected && cycle && method
                    ? { autoRenew: true, plan: selected.code, billingCycle: cycle, paymentMethod: method,
                        payerPhone: MOBILE_MONEY.includes(method) ? phone : null }
                    : { autoRenew: false },
            );
            await queryClient.invalidateQueries({ queryKey: ["subscription"] });
            await queryClient.invalidateQueries({ queryKey: ["billing"] });
            void message.success(t("trial.started"));
            onStarted();
        } catch (e) {
            if (e instanceof ApiError && e.code === "validation_failed") {
                setErrors(Object.fromEntries(e.fieldErrors.map((f) => [f.field, t(f.messageKey, ...f.args)])));
            } else {
                setGlobal(errorMessage(e));
            }
        } finally {
            setBusy(false);
        }
    };

    return (
        <Modal
            open={open}
            title={t("trial.modal.title")}
            okText={t("trial.confirm")}
            cancelText={t("common.cancel")}
            onOk={() => void confirm()}
            onCancel={onClose}
            okButtonProps={{ disabled: !canConfirm, loading: busy }}
            width={560}
            destroyOnHidden
        >
            <Typography.Paragraph>{t("trial.modal.text", options.trial.days, trialEnd.format("DD/MM/YYYY"))}</Typography.Paragraph>
            {global && <Alert type="error" showIcon title={global} style={{ marginBottom: 12 }} />}

            <div className="fms-switch-row">
                <Switch checked={autoRenew} onChange={setAutoRenew} disabled={priced.length === 0} id="auto-renew" />
                <label htmlFor="auto-renew">
                    <strong>{t("trial.autoRenew.label")}</strong>
                    <small>{priced.length === 0 ? t("trial.autoRenew.noPrice") : t("trial.autoRenew.help")}</small>
                </label>
            </div>

            {!autoRenew && priced.length > 0 && (
                <Typography.Paragraph type="secondary" style={{ marginTop: 12 }}>{t("trial.autoRenew.off")}</Typography.Paragraph>
            )}

            {autoRenew && selected && (
                <Form layout="vertical" style={{ marginTop: 16 }} requiredMark={false}>
                    <div className="fms-form-2col">
                        <Form.Item label={t("trial.plan")} validateStatus={errors["plan"] ? "error" : ""} help={errors["plan"]}>
                            <Select value={selected.code} onChange={setPlan}
                                    options={priced.map((p) => ({ value: p.code, label: p.name }))} />
                        </Form.Item>
                        <Form.Item label={t("trial.cycle")} validateStatus={errors["billingCycle"] ? "error" : ""}
                                   help={errors["billingCycle"]}>
                            <Select value={cycle ?? undefined} onChange={setCycle}
                                    options={cycles.map((c) => ({ value: c, label: `${t(`plans.cycle.${c}`)} · ${priceLabel(selected, c)}` }))} />
                        </Form.Item>
                    </div>
                    <PaymentMethodField methods={options.paymentMethods} method={method} onMethod={setMethod} phone={phone}
                                        onPhone={setPhone} methodError={errors["paymentMethod"]} phoneError={errors["payerPhone"]} />
                    {amount && cycle && (
                        <Checkbox checked={consent} onChange={(e) => setConsent(e.target.checked)}>
                            {t("trial.autoRenew.consent", amount, t(`plans.per.${cycle}`), trialEnd.format("DD/MM/YYYY"))}
                        </Checkbox>
                    )}
                </Form>
            )}
        </Modal>
    );
}
