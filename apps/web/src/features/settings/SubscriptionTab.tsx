import { useEffect, useState } from "react";
import { Alert, App, Button, Descriptions, Form, Select, Skeleton, Switch, Tag, Typography } from "antd";
import { useNavigate } from "@tanstack/react-router";
import { useQueryClient } from "@tanstack/react-query";
import {
    billingApi,
    subscriptionKeys,
    useBillingOptions,
    useCurrentSubscription,
    usePlans,
    MOBILE_MONEY,
    type BillingCycle,
    type PaymentMethod,
} from "../onboarding/api";
import { PaymentMethodField } from "../onboarding/PaymentMethodField";
import { priceLabel } from "../onboarding/planContent.ts";
import { ApiError } from "@/lib/api.ts";
import { errorMessage } from "@/lib/errors.ts";
import { formatDate } from "@/lib/format.ts";
import { t } from "@/i18n/t.ts";

/** Settings › Subscription (owner): current plan, and the automatic payment consent, which can be withdrawn. */
export function SubscriptionTab() {
    const navigate = useNavigate();
    const { message } = App.useApp();
    const queryClient = useQueryClient();
    const current = useCurrentSubscription();
    const plans = usePlans();
    const options = useBillingOptions();
    const pref = options.data?.preference ?? null;

    const [autoRenew, setAutoRenew] = useState(false);
    const [plan, setPlan] = useState<string | null>(null);
    const [cycle, setCycle] = useState<BillingCycle | null>(null);
    const [method, setMethod] = useState<PaymentMethod | null>(null);
    const [phone, setPhone] = useState("");
    const [errors, setErrors] = useState<Record<string, string>>({});
    const [global, setGlobal] = useState<string | null>(null);
    const [busy, setBusy] = useState(false);

    useEffect(() => {
        if (options.data && current.data) {
            setAutoRenew(pref?.autoRenew ?? false);
            setPlan(pref?.plan ?? current.data.plan);
            setCycle(pref?.billingCycle ?? current.data.billingCycle ?? "MONTHLY");
            setMethod(pref?.paymentMethod ?? options.data.paymentMethods[0] ?? null);
            setPhone(pref?.payerPhone ?? options.data.defaultPayerPhone ?? "");
        }
    }, [options.data, current.data]);

    if (!current.data || !plans.data || !options.data) {
        return current.isError || options.isError
            ? <Alert type="error" showIcon title={errorMessage(current.error ?? options.error)} />
            : <Skeleton active />;
    }

    const priced = plans.data.filter((p) => Object.keys(p.prices).length > 0);
    const selected = priced.find((p) => p.code === plan);
    const cycles = selected ? (Object.keys(selected.prices) as BillingCycle[]) : [];
    const sub = current.data;
    const until = sub.status === "TRIALING" ? sub.trialEndsAt : sub.currentPeriodEnd;

    const save = async () => {
        setBusy(true);
        setErrors({});
        setGlobal(null);
        try {
            await billingApi.updatePreference(
                autoRenew && plan && cycle && method
                    ? { autoRenew: true, plan, billingCycle: cycle, paymentMethod: method,
                        payerPhone: MOBILE_MONEY.includes(method) ? phone : null, version: pref?.version ?? null }
                    : { autoRenew: false, version: pref?.version ?? null },
            );
            await queryClient.invalidateQueries({ queryKey: subscriptionKeys.options });
            void message.success(t("settings.subscription.saved"));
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
        <div style={{ maxWidth: 760, display: "grid", gap: 16 }}>
            <section className="fms-panel">
                <Descriptions column={1} size="small" items={[
                    { key: "plan", label: t("settings.subscription.current"), children: sub.planName },
                    { key: "status", label: t("settings.subscription.status"),
                        children: <Tag>{t(`subscription.status.${sub.status}`)}</Tag> },
                    ...(until ? [{ key: "until", label: t("settings.subscription.until"), children: formatDate(until) }] : []),
                    { key: "auto", label: t("settings.subscription.autoRenew"),
                        children: pref?.autoRenew && pref.consentedAt
                            ? t("settings.subscription.autoRenew.on", formatDate(pref.consentedAt))
                            : t("settings.subscription.autoRenew.off") },
                ]} />
                {sub.status !== "ACTIVE" && sub.status !== "GRACE" && (
                    <Button type="primary" style={{ marginTop: 12 }} onClick={() => void navigate({ to: "/abonnement/choisir" })}>
                        {t("plans.title")}
                    </Button>
                )}
            </section>

            <section className="fms-panel">
                {global && <Alert type="error" showIcon title={global} style={{ marginBottom: 12 }} />}
                <div className="fms-switch-row">
                    <Switch checked={autoRenew} onChange={setAutoRenew} disabled={priced.length === 0} id="pref-auto" />
                    <label htmlFor="pref-auto">
                        <strong>{t("settings.subscription.autoRenew")}</strong>
                        <small>{priced.length === 0 ? t("trial.autoRenew.noPrice") : t("settings.subscription.autoRenew.help")}</small>
                    </label>
                </div>
                {autoRenew && (
                    <Form layout="vertical" style={{ marginTop: 16 }} requiredMark={false}>
                        <div className="fms-form-2col">
                            <Form.Item label={t("trial.plan")} validateStatus={errors["plan"] ? "error" : ""} help={errors["plan"]}>
                                <Select value={plan ?? undefined} onChange={(v) => { setPlan(v); setCycle(null); }}
                                        options={priced.map((p) => ({ value: p.code, label: p.name }))} />
                            </Form.Item>
                            <Form.Item label={t("trial.cycle")} validateStatus={errors["billingCycle"] ? "error" : ""}
                                       help={errors["billingCycle"]}>
                                <Select value={cycle ?? undefined} onChange={setCycle}
                                        options={cycles.map((c) => ({ value: c, label: `${t(`plans.cycle.${c}`)} · ${selected ? priceLabel(selected, c) : ""}` }))} />
                            </Form.Item>
                        </div>
                        <PaymentMethodField methods={options.data.paymentMethods} method={method} onMethod={setMethod} phone={phone}
                                            onPhone={setPhone} methodError={errors["paymentMethod"]} phoneError={errors["payerPhone"]} />
                    </Form>
                )}
                {!autoRenew && (
                    <Typography.Paragraph type="secondary" style={{ marginTop: 12 }}>
                        {t("settings.subscription.autoRenew.offText")}
                    </Typography.Paragraph>
                )}
                <Button type="primary" loading={busy} onClick={() => void save()} style={{ marginTop: 12 }}>{t("common.save")}</Button>
            </section>
        </div>
    );
}
