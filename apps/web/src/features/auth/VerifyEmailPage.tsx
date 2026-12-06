import { useEffect, useState } from "react";
import { Button, Result, Spin } from "antd";
import { useNavigate, useSearch } from "@tanstack/react-router";
import { verifySignupOnce } from "./api.ts";
import { applySignIn } from "@/lib/session";
import { ApiError } from "@/lib/api";
import { t } from "@/i18n/t";

/**
 * Target of the e-mail link. The click creates the organisation and the owner's account and signs them in; the
 * owner then chooses a subscription.
 */
export function VerifyEmailPage() {
    const { token } = useSearch({ from: "/neutral/inscription/confirmer" });
    const navigate = useNavigate();
    const [failure, setFailure] = useState<"expired" | "invalid" | null>(token ? null : "invalid");

    useEffect(() => {
        if (!token) {
            return;
        }
        verifySignupOnce(token)
            .then((view) => {
                applySignIn(view);
                void navigate({ to: "/abonnement/choisir", replace: true });
            })
            .catch((e: unknown) => setFailure(e instanceof ApiError && e.code === "token_expired" ? "expired" : "invalid"));
    }, [token, navigate]);

    if (!failure) {
        return (
            <div className="fms-center-block">
                <Spin size="large" />
                <p>{t("auth.verify.loading")}</p>
            </div>
        );
    }
    return (
        <Result
            status="warning"
            title={t("auth.verify.failed.title")}
            subTitle={t(failure === "expired" ? "auth.verify.expired.text" : "auth.verify.invalid.text")}
            extra={[
                <Button key="signup" type={failure === "expired" ? "primary" : "default"}
                        onClick={() => void navigate({ to: "/inscription" })}>
                    {t("auth.login.signupLink")}
                </Button>,
                <Button key="login" type={failure === "invalid" ? "primary" : "default"}
                        onClick={() => void navigate({ to: "/connexion" })}>
                    {t("auth.signup.loginLink")}
                </Button>,
            ]}
        />
    );
}
