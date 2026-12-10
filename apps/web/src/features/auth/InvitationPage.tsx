import { useEffect, useState } from "react";
import { Controller, useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Alert, Button, Form, Input, Result, Skeleton } from "antd";
import { Link, useNavigate, useSearch } from "@tanstack/react-router";
import { useQueryClient } from "@tanstack/react-query";
import { AuthHeading } from "./AuthLayout";
import { api, post } from "@/lib/api";
import { applySignIn, getSession, logout, type SignInView } from "@/lib/session";
import type { InvitationLookup } from "../team/types";
import { applyServerErrors } from "@/lib/forms";
import { errorMessage } from "@/lib/errors";
import { formatDate } from "@/lib/format";
import { t } from "@/i18n/t";

const required = t("validation.required");
const schema = z
    .object({
        fullName: z.string().trim().min(1, required),
        phone: z.string().trim().min(1, required),
        password: z.string().min(12, t("auth.password.rule")),
        confirm: z.string().min(1, required),
    })
    .refine((v) => v.password === v.confirm, { path: ["confirm"], message: t("auth.password.mismatch") });
type Values = z.infer<typeof schema>;

/**
 * First sign-in of an invited member (link of the invitation e-mail): he gives his name, phone and password; the
 * click proved the address. Signed in on success. Someone already signed in on this browser is signed out first.
 */
export function InvitationPage() {
    const { token } = useSearch({ from: "/neutral/invitation" });
    const navigate = useNavigate();
    const queryClient = useQueryClient();
    const [lookup, setLookup] = useState<InvitationLookup | null>(null);
    const [failure, setFailure] = useState<string | null>(null);
    const [errors, setErrors] = useState<string[]>([]);
    const { control, handleSubmit, setError, formState: { errors: fieldErrors, isSubmitting } } =
        useForm<Values>({ resolver: zodResolver(schema), defaultValues: { fullName: "", phone: "", password: "", confirm: "" } });

    useEffect(() => {
        if (!token) {
            setFailure(t("invitation.invalid"));
            return;
        }
        api<InvitationLookup>(`/api/auth/invitation?token=${encodeURIComponent(token)}`)
            .then(setLookup)
            .catch((e: unknown) => setFailure(errorMessage(e)));
    }, [token]);

    const onSubmit = handleSubmit(async (v) => {
        setErrors([]);
        try {
            if (getSession().me) {
                await logout();
                queryClient.clear();
            }
            const view = await post<SignInView>("/api/auth/invitation/accept",
                { token, fullName: v.fullName.trim(), phone: v.phone.trim(), password: v.password });
            applySignIn(view);
            void navigate({ to: "/" });
        } catch (e) {
            setErrors(applyServerErrors(e, setError, ["fullName", "phone", "password"]));
        }
    });

    if (failure) {
        return <Result status="warning" title={t("invitation.failed.title")} subTitle={failure}
                       extra={<Link to="/connexion">{t("auth.backToLogin")}</Link>} />;
    }
    if (!lookup) {
        return <Skeleton active />;
    }
    return (
        <>
            <AuthHeading title={t("invitation.title", lookup.organisationName)}
                         subtitle={t("invitation.subtitle", lookup.invitedBy, t(`enum.Role.${lookup.role}`), formatDate(lookup.expiresAt))} />
            {errors.map((m) => <Alert key={m} type="error" showIcon title={m} style={{ marginBottom: 16 }} />)}
            <Form layout="vertical" requiredMark={false} onSubmitCapture={(e) => { e.preventDefault(); void onSubmit(); }}>
                <Form.Item label={t("auth.email")}>
                    <Input size="large" value={lookup.email} disabled />
                </Form.Item>
                <Form.Item label={t("auth.signup.fullName")} validateStatus={fieldErrors.fullName ? "error" : ""} help={fieldErrors.fullName?.message}>
                    <Controller name="fullName" control={control} render={({ field }) => (
                        <Input {...field} size="large" autoComplete="name" autoFocus maxLength={60} />
                    )} />
                </Form.Item>
                <Form.Item label={t("auth.signup.phone")} validateStatus={fieldErrors.phone ? "error" : ""} help={fieldErrors.phone?.message}>
                    <Controller name="phone" control={control} render={({ field }) => (
                        <Input {...field} size="large" type="tel" inputMode="tel" autoComplete="tel" maxLength={20} />
                    )} />
                </Form.Item>
                <Form.Item label={t("auth.password")} validateStatus={fieldErrors.password ? "error" : ""}
                           help={fieldErrors.password?.message ?? t("auth.password.rule")}>
                    <Controller name="password" control={control} render={({ field }) => (
                        <Input.Password {...field} size="large" autoComplete="new-password" />
                    )} />
                </Form.Item>
                <Form.Item label={t("auth.password.confirm")} validateStatus={fieldErrors.confirm ? "error" : ""}
                           help={fieldErrors.confirm?.message}>
                    <Controller name="confirm" control={control} render={({ field }) => (
                        <Input.Password {...field} size="large" autoComplete="new-password" />
                    )} />
                </Form.Item>
                <Button type="primary" htmlType="submit" size="large" block loading={isSubmitting}>{t("invitation.submit")}</Button>
            </Form>
        </>
    );
}
