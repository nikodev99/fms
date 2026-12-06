import { Alert, Tabs } from "antd";
import { useNavigate, useSearch } from "@tanstack/react-router";
import { SecurityTab } from "./SecurityTab";
import { SubscriptionTab } from "./SubscriptionTab";
import { useSession } from "@/lib/session.ts";
import { t } from "@/i18n/t.ts";

export type SettingsTab = "security" | "subscription";

/** Settings: the tabs of this slice. The desktop's other sections (payroll, provisions...) come with their modules. */
export function SettingsPage() {
    const { tab = "security" } = useSearch({ from: "/app/settings" });
    const navigate = useNavigate();
    const { me } = useSession();
    const owner = me?.role === "OWNER";

    return (
        <div className="fms-panel">
            <Tabs
                activeKey={tab}
                onChange={(key) => void navigate({ to: "/settings", search: { tab: key as SettingsTab }, replace: true })}
                items={[
                    { key: "security", label: t("settings.tab.security"), children: <SecurityTab /> },
                    {
                        key: "subscription",
                        label: t("settings.tab.subscription"),
                        children: owner ? <SubscriptionTab /> : <Alert type="info" showIcon title={t("settings.subscription.ownerOnly")} />,
                    },
                ]}
            />
        </div>
    );
}
