import { Radio, Space, Switch, Typography } from "antd";
import { useSettingsSection, SettingsCard } from "../SettingsForm";
import type { DistributionMode, FundPolicyForm } from "../api";
import { useFeature } from "../access";
import { Field } from "@/components/Field";
import { t } from "@/i18n/t";

type Values = { loansFunded: boolean; distribution: DistributionMode };

const MODES: DistributionMode[] = ["DAY_DUES", "DAY_DUES_THEN_LATE", "PRIORITY"];

/**
 * Settings › Provisions › Envelopes (owner, Standard). How the validated collections are shared out among the
 * envelopes (ADR SaaS-014: each its day's due by default) and whether they fund the loans (ADR SaaS-013). Shown only
 * with the envelopes (fund_accounting).
 */
export function EnvelopesPolicySection() {
    const feature = useFeature("fund_accounting");
    const state = useSettingsSection<FundPolicyForm, Values>({
        name: "funds",
        section: "FUNDS",
        toValues: (form) => ({ loansFunded: form.loansFunded, distribution: form.distribution }),
        toBody: (values, loaded) => ({ version: loaded.version, ...values }),
        fields: ["loansFunded", "distribution"],
        savedKey: "funds.policy.saved",
    });
    if (!feature.entitled) {
        return null;
    }
    return (
        <SettingsCard titleKey="funds.policy.title" descriptionKey="funds.policy.description" section="FUNDS" state={state}>
            <Field control={state.form.control} name="distribution" label={t("funds.distribution.label")}>
                {(f) => (
                    <Radio.Group id="distribution" value={f.value} onChange={(e) => f.onChange(e.target.value)}
                                 className="fms-choice-list">
                        <Space orientation="vertical" size={10}>
                            {MODES.map((m) => (
                                <Radio key={m} value={m}>
                                    <div>
                                        <Typography.Text strong>{t(`funds.distribution.${m}`)}</Typography.Text>
                                        {m === "DAY_DUES" && <Typography.Text type="secondary"> · {t("funds.distribution.default")}</Typography.Text>}
                                        <Typography.Paragraph type="secondary" style={{ margin: 0 }}>
                                            {t(`funds.distribution.${m}.help`)}
                                        </Typography.Paragraph>
                                    </div>
                                </Radio>
                            ))}
                        </Space>
                    </Radio.Group>
                )}
            </Field>
            <Field control={state.form.control} name="loansFunded" label={t("funds.loans.label")}>
                {(f) => (
                    <div>
                        <Switch id="loansFunded" checked={f.value} onChange={(v) => f.onChange(v)} />
                        <Typography.Paragraph type="secondary" style={{ marginTop: 8, marginBottom: 0 }}>
                            {t(f.value ? "funds.loans.on" : "funds.loans.off")}
                        </Typography.Paragraph>
                    </div>
                )}
            </Field>
        </SettingsCard>
    );
}
