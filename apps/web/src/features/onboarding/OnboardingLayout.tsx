import { Outlet } from "@tanstack/react-router";
import { Result } from "antd";
import { ClockCircleOutlined } from "@ant-design/icons";
import { UserMenu } from "@/app/layout/UserMenu";
import { useRequireSession } from "@/app/useRequireSession.ts";
import { useSession } from "@/lib/session.ts";
import { t } from "@/i18n/t.ts";
import {LogoMark} from "@/app/layout/Logo.tsx";

/**
 * Signed-in pages before the subscription exists (plan choice, payment, waiting page): no sidebar (nothing usable
 * yet), just the brand and the user.
 */
export function OnboardingLayout() {
    useRequireSession();
    return (
        <div className="fms-onboarding">
            <header className="fms-onboarding-bar">
                <div className="fms-onboarding-brand">
                    <LogoMark size={30} />
                    <strong>FMS</strong>
                </div>
                <UserMenu showSettings={false} />
            </header>
            <main className="fms-onboarding-main">
                <Outlet />
            </main>
        </div>
    );
}

/** Not the owner, and no subscription yet: nothing to do but wait for the owner. */
export function PendingPage() {
    const { me } = useSession();
    return (
        <div className="fms-panel">
            <Result icon={<ClockCircleOutlined />} title={t("pending.title")}
                    subTitle={t("pending.text", me?.organisation.name ?? "")} />
        </div>
    );
}
