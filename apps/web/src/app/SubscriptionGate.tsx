import { useEffect, type ReactNode } from "react";
import { Alert, Spin } from "antd";
import { useNavigate } from "@tanstack/react-router";
import { useCurrentSubscription } from "../features/onboarding/api";
import { ApiError } from "../lib/api";
import { errorMessage } from "../lib/errors";
import { useSession } from "../lib/session";

/**
 * The application needs a subscription (trial or paid). Without one, the owner goes to the plan choice and anyone
 * else sees the "waiting for the owner" page. An expired one stays readable: the server answers writes with 402.
 */
export function SubscriptionGate({ children }: { children: ReactNode }) {
    const { me } = useSession();
    const current = useCurrentSubscription();
    const navigate = useNavigate();
    const missing = current.error instanceof ApiError && current.error.code === "no_subscription";

    useEffect(() => {
        if (missing) {
            void navigate({ to: me?.role === "OWNER" ? "/abonnement/choisir" : "/abonnement/en-attente", replace: true });
        }
    }, [missing, me?.role, navigate]);

    if (current.data) {
        return <>{children}</>;
    }
    if (current.isError && !missing) {
        return <Alert type="error" showIcon title={errorMessage(current.error)} />;
    }
    return (
        <div className="fms-center-block">
            <Spin />
        </div>
    );
}
