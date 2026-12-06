import { useEffect, useState } from "react";
import { Alert, Button, Result, Segmented, Skeleton, Tag, Typography } from "antd";
import { CheckOutlined, GiftOutlined } from "@ant-design/icons";
import { useNavigate } from "@tanstack/react-router";
import { useBillingOptions, useCurrentSubscription, usePlans, type BillingCycle } from "./api";
import { ESSENTIALS, addedFeatures, limitLines, priceLabel, pricedCycles } from "./planContent.ts";
import { TrialModal } from "./TrialModal";
import { errorMessage } from "@/lib/errors.ts";
import { t } from "@/i18n/t.ts";

/**
 * First screen after sign-up (owner): free trial, or a paid plan now. Also reachable later to subscribe during the
 * trial. Plans, limits and prices come from gu-subscription; nothing here is hard-coded except the wording.
 */
export function ChoosePlanPage() {
    const navigate = useNavigate();
    const plans = usePlans();
    const options = useBillingOptions();
    const current = useCurrentSubscription();
    const [trialOpen, setTrialOpen] = useState(false);
    const cycles = pricedCycles(plans.data ?? []);
    const [cycle, setCycle] = useState<BillingCycle>("MONTHLY");

    useEffect(() => {
        if (cycles.length > 0 && !cycles.includes(cycle)) {
            setCycle(cycles[0]!);
        }
    }, [cycles.join()]);

    if (plans.isError || options.isError) {
        return <Alert type="error" showIcon title={errorMessage(plans.error ?? options.error)} />;
    }
    if (!plans.data || !options.data) {
        return <Skeleton active paragraph={{ rows: 10 }} />;
    }

    const status = current.data?.status;
    if (status === "ACTIVE" || status === "GRACE") {
        return (
            <Result status="info" title={t("subscription.ACTIVE", current.data?.planName)}
                    extra={<Button type="primary" onClick={() => void navigate({ to: "/" })}>{t("celebrate.go")}</Button>} />
        );
    }

    const opts = options.data;
    const trialPlan = plans.data.find((p) => p.code === opts.trial.plan);
    const canPay = opts.checkoutMode !== "UNAVAILABLE";

    return (
        <div className="fms-plans">
            <header className="fms-plans-head">
                <Typography.Title level={2}>{t("plans.title")}</Typography.Title>
                <Typography.Paragraph type="secondary">{t("plans.subtitle")}</Typography.Paragraph>
            </header>

            {opts.checkoutMode === "SIMULATED" && <Alert type="warning" showIcon title={t("plans.devNotice")} />}
            {!canPay && <Alert type="info" showIcon title={t("plans.unavailable")} />}

            {opts.trial.available ? (
                <section className="fms-trial">
                    <div className="fms-trial-icon"><GiftOutlined /></div>
                    <div className="fms-trial-text">
                        <Tag color="processing">{t("plans.trial.badge")}</Tag>
                        <Typography.Title level={4}>
                            {t("plans.trial.title", opts.trial.days, trialPlan?.name ?? opts.trial.plan)}
                        </Typography.Title>
                        <Typography.Text type="secondary">{t("plans.trial.text", trialPlan?.name ?? opts.trial.plan)}</Typography.Text>
                    </div>
                    <Button type="primary" size="large" onClick={() => setTrialOpen(true)}>{t("plans.trial.start")}</Button>
                </section>
            ) : (
                <Typography.Paragraph type="secondary">{t("plans.trial.used")}</Typography.Paragraph>
            )}

            {cycles.length > 1 && (
                <div className="fms-cycle-switch">
                    <Segmented<BillingCycle> value={cycle} onChange={setCycle}
                                             options={cycles.map((c) => ({ value: c, label: t(`plans.cycle.${c}`) }))} />
                </div>
            )}

            <div className="fms-plan-grid">
                {plans.data.map((plan, i) => {
                    const price = priceLabel(plan, cycle);
                    const lower = plans.data[i - 1];
                    const added = addedFeatures(plan, lower);
                    const recommended = plan.code === opts.trial.plan;
                    return (
                        <article key={plan.code} className={`fms-plan${recommended ? " fms-plan-recommended" : ""}`}>
                            {recommended && <span className="fms-plan-ribbon">{t("plans.recommended")}</span>}
                            <h3>{plan.name}</h3>
                            <div className="fms-plan-price">
                                {price ? (
                                    <>
                                        <strong>{price}</strong> <span>{t(`plans.per.${cycle}`)}</span>
                                    </>
                                ) : (
                                    <span className="fms-plan-soon">{t("plans.priceSoon")}</span>
                                )}
                            </div>
                            <ul className="fms-plan-limits">
                                {limitLines(plan).map((line) => <li key={line}>{line}</li>)}
                            </ul>
                            <div className="fms-plan-features">
                                {lower ? <p>{t("plans.includes", lower.name)}</p> : null}
                                <ul>
                                    {(lower ? added : ESSENTIALS).map((f) => (
                                        <li key={f}><CheckOutlined /> {f}</li>
                                    ))}
                                </ul>
                            </div>
                            <Button
                                block
                                size="large"
                                type={recommended ? "primary" : "default"}
                                disabled={!price || !canPay}
                                onClick={() => void navigate({ to: "/abonnement/paiement", search: { plan: plan.code, cycle } })}
                            >
                                {t("plans.choose", plan.name)}
                            </Button>
                        </article>
                    );
                })}
            </div>

            <TrialModal
                open={trialOpen}
                options={opts}
                plans={plans.data}
                onClose={() => setTrialOpen(false)}
                onStarted={() => void navigate({ to: "/" })}
            />
        </div>
    );
}
