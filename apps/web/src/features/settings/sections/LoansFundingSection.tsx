import { Switch, Typography } from "antd";
import { useSettingsSection, SettingsCard } from "../SettingsForm";
import type { FundPolicyForm } from "../api";
import { useFeature } from "../access";
import { Field } from "@/components/Field";
import { t } from "@/i18n/t";

type Values = { loansFunded: boolean };

/**
 * Settings › Provisions › Loans (owner, Standard, ADR SaaS-013): whether the daily collections fill the Emprunts GL
 * with the instalments' share. On by default. Off for a loan repaid from elsewhere: no due, no share, no alert, the
 * instalments are paid by the owner's. Shown only with the envelopes (fund_accounting).
 */
export function LoansFundingSection() {
    const feature = useFeature("fund_accounting");
    const state = useSettingsSection<FundPolicyForm, Values>({
        name: "funds",
        section: "FUNDS",
        toValues: (form) => ({ loansFunded: form.loansFunded }),
        toBody: (values, loaded) => ({ version: loaded.version, loansFunded: values.loansFunded }),
        fields: ["loansFunded"],
        savedKey: "funds.loans.saved",
    });
    if (!feature.entitled) {
        return null;
    }
    return (
        <SettingsCard titleKey="funds.loans.title" descriptionKey="funds.loans.description" section="FUNDS" state={state}>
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
