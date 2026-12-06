import { Outlet } from "@tanstack/react-router";
import { Result } from "antd";
import { ClockCircleOutlined } from "@ant-design/icons";
import { UserMenu } from "@/app/layout/UserMenu";
import { useRequireSession } from "@/app/useRequireSession";
import { useSession } from "@/lib/session.ts";
import { t } from "@/i18n/t.ts";

/** Signed-in pages before the subscription exists: no sidebar (nothing usable yet), just the brand and the user. */
export function OnboardingLayout() {
    useRequireSession();
    return (
        <div className="fms-onboarding">
            <header className="fms-onboarding-bar">
                <div className="fms-onboarding-brand">
                    <svg width="30" height="30" viewBox="0 0 34 34" aria-hidden="true">
                        <circle cx="17" cy="17" r="16" fill="#1d5bb8" />
                        <text x="17" y="21.5" textAnchor="middle" fontSize="11" fontWeight="700" fill="#fff" fontFamily="system-ui">FMS</text>
                    </svg>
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
