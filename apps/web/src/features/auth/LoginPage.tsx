import { useState } from "react";
import { Controller, useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Alert, Button, Form, Input, Typography } from "antd";
import { Link, useNavigate, useSearch } from "@tanstack/react-router";
import { AuthHeading } from "./AuthLayout";
import { CodeStep } from "./CodeStep";
import { authApi } from "./api.ts";
import { applySignIn, type CodeChallenge, type SignInView } from "@/lib/session";
import { errorMessage } from "@/lib/errors";
import { t } from "@/i18n/t";

const schema = z.object({
    email: z.string().trim().min(1, t("validation.required")),
    password: z.string().min(1, t("validation.required")),
});
type Values = z.infer<typeof schema>;

/** Only same-site paths are followed after sign-in (no open redirect). */
export function safeRedirect(target: string | undefined): string {
    return target && target.startsWith("/") && !target.startsWith("//") ? target : "/";
}

export function LoginPage() {
    const navigate = useNavigate();
    const { redirect, reason } = useSearch({ from: "/public/connexion" });
    const [challenge, setChallenge] = useState<CodeChallenge | null>(null);
    const [error, setError] = useState<string | null>(null);
    const {
        control,
        handleSubmit,
        formState: { errors, isSubmitting },
    } = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { email: "", password: "" } });

    const done = (view: SignInView) => {
        applySignIn(view);
        void navigate({ to: safeRedirect(redirect) });
    };

    const onSubmit = handleSubmit(async (values) => {
        setError(null);
        try {
            const view = await authApi.login(values.email, values.password);
            if (view.status === "CODE_REQUIRED" && view.challenge) {
                setChallenge(view.challenge);
            } else {
                done(view);
            }
        } catch (e) {
            setError(errorMessage(e));
        }
    });

    if (challenge) {
        return (
            <>
                <AuthHeading title={t("auth.code.title")} />
                <CodeStep
                    challenge={challenge}
                    text={(masked) => t("auth.code.text", masked)}
                    onSubmit={async (code) => done(await authApi.verifyCode(challenge.challengeId, code))}
                    onResend={() => authApi.resendCode(challenge.challengeId)}
                    onBack={() => setChallenge(null)}
                />
            </>
        );
    }

    return (
        <>
            <AuthHeading title={t("auth.login.title")} subtitle={t("auth.login.subtitle")} />
            {reason === "idle" && !error && (
                <Alert type="info" showIcon title={t("auth.login.idle")} style={{ marginBottom: 16 }} />
            )}
            {error && <Alert type="error" showIcon title={error} style={{ marginBottom: 16 }} />}
            <Form layout="vertical" onSubmitCapture={(e) => { e.preventDefault(); void onSubmit(); }} requiredMark={false}>
                <Form.Item label={t("auth.email")} validateStatus={errors.email ? "error" : ""} help={errors.email?.message}>
                    <Controller name="email" control={control} render={({ field }) => (
                        <Input {...field} size="large" type="email" autoComplete="username" inputMode="email" autoFocus />
                    )} />
                </Form.Item>
                <Form.Item
                    label={
                        <span className="fms-label-row">
              {t("auth.password")}
                            <Link to="/mot-de-passe/oublie" tabIndex={-1}>{t("auth.login.forgot")}</Link>
            </span>
                    }
                    validateStatus={errors.password ? "error" : ""}
                    help={errors.password?.message}
                >
                    <Controller name="password" control={control} render={({ field }) => (
                        <Input.Password {...field} size="large" autoComplete="current-password" />
                    )} />
                </Form.Item>
                <Button type="primary" htmlType="submit" size="large" block loading={isSubmitting}>
                    {t("auth.login.submit")}
                </Button>
            </Form>
            <Typography.Paragraph className="fms-auth-switch">
                {t("auth.login.noAccount")} <Link to="/inscription">{t("auth.login.signupLink")}</Link>
            </Typography.Paragraph>
        </>
    );
}
