import { useState } from "react";
import { Controller, useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Alert, Button, Form, Input, Result } from "antd";
import { MailOutlined } from "@ant-design/icons";
import { Link, useNavigate, useSearch } from "@tanstack/react-router";
import { AuthHeading } from "./AuthLayout";
import { authApi } from "./api.ts";
import { applyServerErrors } from "@/lib/forms.ts";
import { errorMessage } from "@/lib/errors.ts";
import { t } from "@/i18n/t";

const emailSchema = z.object({ email: z.string().trim().min(1, t("validation.required")) });

/** Same answer whether the address has an account or not. */
export function ForgotPasswordPage() {
    const [sentTo, setSentTo] = useState<string | null>(null);
    const [error, setError] = useState<string | null>(null);
    const { control, handleSubmit, formState: { errors, isSubmitting } } = useForm<z.infer<typeof emailSchema>>({
        resolver: zodResolver(emailSchema),
        defaultValues: { email: "" },
    });

    const onSubmit = handleSubmit(async ({ email }) => {
        setError(null);
        try {
            await authApi.forgotPassword(email);
            setSentTo(email.trim());
        } catch (e) {
            setError(errorMessage(e));
        }
    });

    if (sentTo) {
        return (
            <Result icon={<MailOutlined style={{ color: "#1d5bb8" }} />} title={t("auth.signup.sent.title")}
                    subTitle={t("auth.forgot.sent", sentTo)}
                    extra={<Link to="/connexion">{t("auth.backToLogin")}</Link>} />
        );
    }
    return (
        <>
            <AuthHeading title={t("auth.forgot.title")} subtitle={t("auth.forgot.subtitle")} />
            {error && <Alert type="error" showIcon title={error} style={{ marginBottom: 16 }} />}
            <Form layout="vertical" requiredMark={false} onSubmitCapture={(e) => { e.preventDefault(); void onSubmit(); }}>
                <Form.Item label={t("auth.email")} validateStatus={errors.email ? "error" : ""} help={errors.email?.message}>
                    <Controller name="email" control={control} render={({ field }) => (
                        <Input {...field} size="large" type="email" inputMode="email" autoComplete="email" autoFocus />
                    )} />
                </Form.Item>
                <Button type="primary" htmlType="submit" size="large" block loading={isSubmitting}>
                    {t("auth.forgot.submit")}
                </Button>
            </Form>
            <p className="fms-auth-switch"><Link to="/connexion">{t("auth.backToLogin")}</Link></p>
        </>
    );
}

const resetSchema = z
    .object({ password: z.string().min(12, t("auth.password.rule")), confirm: z.string().min(1, t("validation.required")) })
    .refine((v) => v.password === v.confirm, { path: ["confirm"], message: t("auth.password.mismatch") });

export function ResetPasswordPage() {
    const { token } = useSearch({ from: "/neutral/mot-de-passe/nouveau" });
    const navigate = useNavigate();
    const [errors, setErrors] = useState<string[]>([]);
    const [done, setDone] = useState(false);
    const { control, handleSubmit, setError, formState: { errors: fieldErrors, isSubmitting } } =
        useForm<z.infer<typeof resetSchema>>({ resolver: zodResolver(resetSchema), defaultValues: { password: "", confirm: "" } });

    const onSubmit = handleSubmit(async ({ password }) => {
        setErrors([]);
        try {
            await authApi.resetPassword(token ?? "", password);
            setDone(true);
        } catch (e) {
            setErrors(applyServerErrors(e, setError, ["password"]));
        }
    });

    if (done) {
        return (
            <Result status="success" title={t("auth.reset.done")}
                    extra={<Button type="primary" onClick={() => void navigate({ to: "/connexion" })}>
                        {t("auth.login.submit")}
                    </Button>} />
        );
    }
    return (
        <>
            <AuthHeading title={t("auth.reset.title")} subtitle={t("auth.reset.subtitle")} />
            {errors.map((m) => <Alert key={m} type="error" showIcon title={m} style={{ marginBottom: 16 }} />)}
            <Form layout="vertical" requiredMark={false} onSubmitCapture={(e) => { e.preventDefault(); void onSubmit(); }}>
                <Form.Item label={t("auth.password")} validateStatus={fieldErrors.password ? "error" : ""}
                           help={fieldErrors.password?.message ?? t("auth.password.rule")}>
                    <Controller name="password" control={control} render={({ field }) => (
                        <Input.Password {...field} size="large" autoComplete="new-password" autoFocus />
                    )} />
                </Form.Item>
                <Form.Item label={t("auth.password.confirm")} validateStatus={fieldErrors.confirm ? "error" : ""}
                           help={fieldErrors.confirm?.message}>
                    <Controller name="confirm" control={control} render={({ field }) => (
                        <Input.Password {...field} size="large" autoComplete="new-password" />
                    )} />
                </Form.Item>
                <Button type="primary" htmlType="submit" size="large" block loading={isSubmitting}>
                    {t("auth.reset.submit")}
                </Button>
            </Form>
            <p className="fms-auth-switch"><Link to="/connexion">{t("auth.backToLogin")}</Link></p>
        </>
    );
}
