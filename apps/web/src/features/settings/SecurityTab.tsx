import { useState } from "react";
import { Alert, App, Button, Descriptions, Input, Modal, Space, Tag, Typography } from "antd";
import { SafetyCertificateOutlined } from "@ant-design/icons";
import { CodeStep } from "../auth/CodeStep";
import { IdleTimeoutSection } from "./sections/IdleTimeoutSection";
import { meApi } from "../auth/api.ts";
import { updateMe, useSession, type CodeChallenge } from "@/lib/session.ts";
import { ApiError } from "@/lib/api.ts";
import { errorMessage } from "@/lib/errors.ts";
import { t } from "@/i18n/t.ts";

type Step = { kind: "closed" } | { kind: "password"; action: "enable" | "disable" } | { kind: "code"; challenge: CodeChallenge };

/** Settings › Security: the account, two-step verification by e-mail code and the automatic sign-out delay. */
export function SecurityTab() {
    const { me } = useSession();
    const { message } = App.useApp();
    const [step, setStep] = useState<Step>({ kind: "closed" });
    const [password, setPassword] = useState("");
    const [error, setError] = useState<string | null>(null);
    const [busy, setBusy] = useState(false);

    if (!me) {
        return null;
    }

    const close = () => {
        setStep({ kind: "closed" });
        setPassword("");
        setError(null);
    };

    const submitPassword = async () => {
        if (step.kind !== "password") {
            return;
        }
        setBusy(true);
        setError(null);
        try {
            if (step.action === "enable") {
                setStep({ kind: "code", challenge: await meApi.startTwoFactor(password) });
                setPassword("");
            } else {
                updateMe(await meApi.disableTwoFactor(password));
                void message.success(t("settings.twoFactor.disabled"));
                close();
            }
        } catch (e) {
            setError(e instanceof ApiError && e.code === "validation_failed" && e.fieldErrors[0]
                ? t(e.fieldErrors[0].messageKey, ...e.fieldErrors[0].args)
                : errorMessage(e));
        } finally {
            setBusy(false);
        }
    };

    return (
        <Space orientation="vertical" size={16} style={{ width: "100%", maxWidth: 760 }}>
            <section className="fms-panel">
                <Typography.Title level={5} style={{ marginTop: 0 }}>{t("settings.account")}</Typography.Title>
                <Descriptions column={1} size="small" items={[
                    { key: "name", label: t("auth.signup.fullName"), children: me.fullName },
                    { key: "email", label: t("auth.email"), children: me.email },
                    { key: "org", label: t("auth.signup.organisationName"), children: me.organisation.name },
                    { key: "role", label: t("user.role"), children: t(`enum.Role.${me.role}`) },
                ]} />
            </section>

            <section className="fms-panel fms-2fa">
                <div className="fms-2fa-icon"><SafetyCertificateOutlined /></div>
                <div className="fms-2fa-body">
                    <Typography.Title level={5} style={{ marginTop: 0 }}>
                        {t("settings.twoFactor.title")}{" "}
                        <Tag color={me.twoFactorEnabled ? "success" : "default"}>
                            {t(me.twoFactorEnabled ? "settings.twoFactor.on" : "settings.twoFactor.off")}
                        </Tag>
                    </Typography.Title>
                    <Typography.Paragraph type="secondary">{t("settings.twoFactor.text", me.email)}</Typography.Paragraph>
                    <Button type={me.twoFactorEnabled ? "default" : "primary"} danger={me.twoFactorEnabled}
                            onClick={() => setStep({ kind: "password", action: me.twoFactorEnabled ? "disable" : "enable" })}>
                        {t(me.twoFactorEnabled ? "settings.twoFactor.disable" : "settings.twoFactor.enable")}
                    </Button>
                </div>
            </section>

            <section className="fms-panel">
                <IdleTimeoutSection />
            </section>

            <Modal
                open={step.kind !== "closed"}
                title={t("settings.twoFactor.title")}
                onCancel={close}
                footer={step.kind === "password" ? undefined : null}
                okText={t("settings.continue")}
                cancelText={t("common.cancel")}
                onOk={() => void submitPassword()}
                okButtonProps={{ loading: busy, disabled: password.length === 0, danger: step.kind === "password" && step.action === "disable" }}
                destroyOnHidden
            >
                {step.kind === "password" && (
                    <Space orientation="vertical" style={{ width: "100%" }}>
                        {step.action === "disable" && <Alert type="warning" showIcon title={t("settings.twoFactor.disableWarning")} />}
                        <Typography.Text>{t("settings.twoFactor.password")}</Typography.Text>
                        {error && <Alert type="error" showIcon title={error} />}
                        <Input.Password autoFocus autoComplete="current-password" value={password}
                                        onChange={(e) => setPassword(e.target.value)} onPressEnter={() => void submitPassword()} />
                    </Space>
                )}
                {step.kind === "code" && (
                    <CodeStep
                        challenge={step.challenge}
                        text={(masked) => t("settings.twoFactor.codeText", masked)}
                        submitLabel={t("settings.twoFactor.enable")}
                        onSubmit={async (code) => {
                            updateMe(await meApi.confirmTwoFactor(step.challenge.challengeId, code));
                            void message.success(t("settings.twoFactor.enabled"));
                            close();
                        }}
                        onResend={() => meApi.resendTwoFactor(step.challenge.challengeId)}
                    />
                )}
            </Modal>
        </Space>
    );
}
