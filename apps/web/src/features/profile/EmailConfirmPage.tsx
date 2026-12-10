import { useEffect, useState } from "react";
import { Button, Result, Spin } from "antd";
import { useNavigate, useSearch } from "@tanstack/react-router";
import { confirmEmailOnce } from "./api";
import { api } from "@/lib/api";
import { getSession, updateMe, type Me } from "@/lib/session";
import { errorMessage } from "@/lib/errors";
import { t } from "@/i18n/t";

/** Link sent to the new address of a profile: opening it makes it the sign-in address. Works signed in or not. */
export function EmailConfirmPage() {
    const { token } = useSearch({ from: "/neutral/profil/email" });
    const navigate = useNavigate();
    const [state, setState] = useState<"pending" | "done" | string>("pending");

    useEffect(() => {
        if (!token) {
            setState(t("profile.email.confirm.invalid"));
            return;
        }
        confirmEmailOnce(token)
            .then(async () => {
                if (getSession().me) updateMe(await api<Me>("/api/me"));
                setState("done");
            })
            .catch((e: unknown) => setState(errorMessage(e)));
    }, [token]);

    if (state === "pending") return <div style={{ textAlign: "center", padding: 32 }}><Spin /></div>;
    const signedIn = getSession().me !== null;
    const next = (
        <Button type="primary" onClick={() => void navigate({ to: signedIn ? "/profile" : "/connexion" })}>
            {signedIn ? t("profile.email.confirm.toProfile") : t("auth.login.submit")}
        </Button>
    );
    return state === "done"
        ? <Result status="success" title={t("profile.email.confirm.done")} subTitle={t("profile.email.confirm.doneText")} extra={next} />
        : <Result status="warning" title={t("profile.email.confirm.failed")} subTitle={state} extra={next} />;
}
