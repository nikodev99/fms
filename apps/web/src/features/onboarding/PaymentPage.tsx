import { useCallback, useEffect, useState } from "react";
import { Alert, Button, Form, Result, Skeleton, Typography } from "antd";
import { ArrowLeftOutlined, LockOutlined } from "@ant-design/icons";
import { useNavigate, useSearch } from "@tanstack/react-router";
import { useQueryClient } from "@tanstack/react-query";
import { billingApi, useBillingOptions, usePlans, MOBILE_MONEY, type CheckoutView, type PaymentMethod } from "./api";
import { PaymentMethodField } from "./PaymentMethodField";
import { Celebration } from "./Celebration";
import { priceLabel } from "./planContent.ts";
import { ApiError } from "@/lib/api.ts";
import { errorMessage } from "@/lib/errors.ts";
import { t } from "@/i18n/t.ts";

/**
 * Pay a plan now. The server issues (or reuses) the invoice and hands it to the payment gateway:
 * - dev (SIMULATED): paid at once → celebration → dashboard;
 * - GU Pay (later): REDIRECT to GU Pay's page; the plan is activated only when GU Pay confirms the payment.
 */
export function PaymentPage() {
    const { plan: planCode, cycle } = useSearch({ from: "/onboarding/abonnement/paiement" });
    const navigate = useNavigate();
    const queryClient = useQueryClient();
    const plans = usePlans();
    const options = useBillingOptions();
    const [method, setMethod] = useState<PaymentMethod | null>(null);
    const [phone, setPhone] = useState("");
    const [busy, setBusy] = useState(false);
    const [errors, setErrors] = useState<Record<string, string>>({});
    const [global, setGlobal] = useState<string | null>(null);
    const [paid, setPaid] = useState<CheckoutView | null>(null);

    useEffect(() => {
        if (options.data) {
            setMethod((m) => m ?? options.data.paymentMethods[0] ?? null);
            setPhone((p) => p || options.data.defaultPayerPhone || "");
        }
    }, [options.data]);

    const goToDashboard = useCallback(() => void navigate({ to: "/", replace: true }), [navigate]);

    if (!plans.data || !options.data) {
        return plans.isError || options.isError
            ? <Alert type="error" showIcon title={errorMessage(plans.error ?? options.error)} />
            : <Skeleton active paragraph={{ rows: 8 }} />;
    }

    const plan = plans.data.find((p) => p.code === planCode);
    const amount = plan ? priceLabel(plan, cycle) : null;
    if (!plan || !amount) {
        return (
            <Result status="warning" title={t("pay.unknownPlan")}
                    extra={<Button onClick={() => void navigate({ to: "/abonnement/choisir" })}>{t("pay.back")}</Button>} />
        );
    }

    const pay = async () => {
        if (!method) {
            setErrors({ paymentMethod: t("validation.required") });
            return;
        }
        setBusy(true);
        setErrors({});
        setGlobal(null);
        try {
            const result = await billingApi.checkout({
                plan: plan.code,
                billingCycle: cycle,
                paymentMethod: method,
                payerPhone: MOBILE_MONEY.includes(method) ? phone : null,
            });
            if (result.status === "REDIRECT" && result.redirectUrl) {
                setGlobal(t("pay.redirecting"));
                window.location.assign(result.redirectUrl);
                return;
            }
            await queryClient.invalidateQueries({ queryKey: ["subscription"] });
            setPaid(result);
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
        <div className="fms-pay">
            <Button type="link" icon={<ArrowLeftOutlined />} style={{ paddingInline: 0 }}
                    onClick={() => void navigate({ to: "/abonnement/choisir" })}>
                {t("pay.back")}
            </Button>
            <Typography.Title level={2}>{t("pay.title")}</Typography.Title>
            {options.data.checkoutMode === "SIMULATED" && <Alert type="warning" showIcon title={t("plans.devNotice")} />}

            <div className="fms-pay-grid">
                <section className="fms-panel">
                    {global && <Alert type={busy ? "info" : "error"} showIcon title={global} style={{ marginBottom: 16 }} />}
                    {errors["plan"] && <Alert type="error" showIcon title={errors["plan"]} style={{ marginBottom: 16 }} />}
                    {errors["billingCycle"] && (
                        <Alert type="error" showIcon title={errors["billingCycle"]} style={{ marginBottom: 16 }} />
                    )}
                    <Form layout="vertical" requiredMark={false}>
                        <PaymentMethodField methods={options.data.paymentMethods} method={method} onMethod={setMethod}
                                            phone={phone} onPhone={setPhone} methodError={errors["paymentMethod"]}
                                            phoneError={errors["payerPhone"]} />
                    </Form>
                    <Button type="primary" size="large" block loading={busy} onClick={() => void pay()}
                            disabled={options.data.checkoutMode === "UNAVAILABLE"}>
                        {t("pay.submit", amount)}
                    </Button>
                    <p className="fms-pay-security"><LockOutlined /> {t("pay.security")}</p>
                </section>

                <aside className="fms-panel fms-pay-summary">
                    <h3>{t("pay.summary")}</h3>
                    <dl>
                        <dt>{t("pay.plan")}</dt>
                        <dd>{plan.name}</dd>
                        <dt>{t("pay.cycle")}</dt>
                        <dd>{t(`plans.cycle.${cycle}`)}</dd>
                        <dt>{t("pay.amount")}</dt>
                        <dd className="fms-pay-amount">{amount}</dd>
                    </dl>
                </aside>
            </div>

            {paid && <Celebration planName={plan.name} invoiceNumber={paid.invoiceNumber} onDone={goToDashboard} />}
        </div>
    );
}
