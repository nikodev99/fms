import { useState } from "react";
import { Controller, useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Alert, App, Button, Form, Input, Result, Typography } from "antd";
import { MailOutlined } from "@ant-design/icons";
import { Link } from "@tanstack/react-router";
import { AuthHeading } from "./AuthLayout";
import { authApi } from "./api.ts";
import { applyServerErrors } from "@/lib/forms.ts";
import { errorMessage } from "@/lib/errors";
import { useCountdown } from "@/lib/useCountdown";
import { t } from "@/i18n/t";

const required = t("validation.required");

/**
 * Comfort checks only (required, confirmation, length). The rules are the shared domain's AccountRules, run by the
 * server; its 422 answers land under the fields.
 */
const schema = z
    .object({
        organisationName: z.string().trim().min(1, required),
        fullName: z.string().trim().min(1, required),
        email: z.string().trim().min(1, required),
        phone: z.string().trim().min(1, required),
        password: z.string().min(12, t("auth.password.rule")),
        confirm: z.string().min(1, required),
    })
    .refine((v) => v.password === v.confirm, { path: ["confirm"], message: t("auth.password.mismatch") });
type Values = z.infer<typeof schema>;
const SERVER_FIELDS = ["organisationName", "fullName", "email", "phone", "password"] as const;

export function SignupPage() {
    const [sentTo, setSentTo] = useState<string | null>(null);
    const [errors, setErrors] = useState<string[]>([]);
    const {
        control,
        handleSubmit,
        setError,
        formState: { errors: fieldErrors, isSubmitting },
    } = useForm<Values>({
        resolver: zodResolver(schema),
        defaultValues: { organisationName: "", fullName: "", email: "", phone: "", password: "", confirm: "" },
    });

    const onSubmit = handleSubmit(async ({ confirm: _confirm, ...request }) => {
        setErrors([]);
        try {
            const { email } = await authApi.signUp(request);
            setSentTo(email);
        } catch (e) {
            setErrors(applyServerErrors(e, setError, SERVER_FIELDS));
        }
    });

    if (sentTo) {
        return <CheckInbox email={sentTo} />;
    }

    const item = (name: keyof Values, label: string, input: (field: object) => React.ReactNode, extra?: string) => (
        <Form.Item label={label} validateStatus={fieldErrors[name] ? "error" : ""}
                   help={fieldErrors[name]?.message ?? extra}>
            <Controller name={name} control={control} render={({ field }) => <>{input(field)}</>} />
        </Form.Item>
    );

    return (
        <>
            <AuthHeading title={t("auth.signup.title")} subtitle={t("auth.signup.subtitle")} />
            {errors.map((m) => <Alert key={m} type="error" showIcon title={m} style={{ marginBottom: 16 }} />)}
            <Form layout="vertical" requiredMark={false} onSubmitCapture={(e) => { e.preventDefault(); void onSubmit(); }}>
                {item("organisationName", t("auth.signup.organisationName"), (f) => (
                    <Input {...f} size="large" placeholder={t("auth.signup.organisationName.prompt")} autoFocus
                           autoComplete="organization" />
                ))}
                {item("fullName", t("auth.signup.fullName"), (f) => <Input {...f} size="large" autoComplete="name" />)}
                <div className="fms-form-2col">
                    {item("email", t("auth.email"), (f) => (
                        <Input {...f} size="large" type="email" inputMode="email" autoComplete="email" />
                    ))}
                    {item("phone", t("auth.signup.phone"), (f) => (
                        <Input {...f} size="large" type="tel" inputMode="tel" autoComplete="tel"
                               placeholder={t("auth.signup.phone.prompt")} />
                    ))}
                </div>
                {item("password", t("auth.password"), (f) => (
                    <Input.Password {...f} size="large" autoComplete="new-password" />
                ), t("auth.password.rule"))}
                {item("confirm", t("auth.password.confirm"), (f) => (
                    <Input.Password {...f} size="large" autoComplete="new-password" />
                ))}
                <Button type="primary" htmlType="submit" size="large" block loading={isSubmitting}>
                    {t("auth.signup.submit")}
                </Button>
            </Form>
            <Typography.Paragraph className="fms-auth-switch">
                {t("auth.signup.hasAccount")} <Link to="/connexion">{t("auth.signup.loginLink")}</Link>
            </Typography.Paragraph>
        </>
    );
}

/** After the form: the link is in the mailbox. The resend answer never says whether the address is known. */
function CheckInbox({ email }: { email: string }) {
    const { message } = App.useApp();
    const [resendAt, setResendAt] = useState(() => Date.now() + 60_000);
    const left = useCountdown(resendAt);
    const resend = async () => {
        try {
            await authApi.resendSignup(email);
            void message.success(t("auth.signup.resent"));
            setResendAt(Date.now() + 60_000);
        } catch (e) {
            void message.error(errorMessage(e));
        }
    };
    return (
        <Result
            icon={<MailOutlined style={{ color: "#1d5bb8" }} />}
            title={t("auth.signup.sent.title")}
            subTitle={
                <>
                    <p>{t("auth.signup.sent.text", email)}</p>
                    <p>{t("auth.signup.sent.spam")}</p>
                </>
            }
            extra={[
                <Button key="resend" disabled={left > 0} onClick={() => void resend()}>
                    {left > 0 ? t("auth.signup.resendIn", left) : t("auth.signup.resend")}
                </Button>,
                <Link key="login" to="/connexion">{t("auth.backToLogin")}</Link>,
            ]}
        />
    );
}
