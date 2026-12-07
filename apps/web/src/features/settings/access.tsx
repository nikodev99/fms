import { Alert, Tag, Tooltip } from "antd";
import { LockOutlined } from "@ant-design/icons";
import { Link } from "@tanstack/react-router";
import { useSettingsAccess, type SettingsFeature, type SettingsSection } from "./api";
import { planLabel } from "@/lib/errors.ts";
import { useSession } from "@/lib/session.ts";
import { t } from "@/i18n/t.ts";

/**
 * What the server would accept, so the screen greys out what would be refused. The server still checks everything
 * (role, subscription, plan): this is comfort, not protection.
 */
export function useSectionAccess(section: SettingsSection) {
    const access = useSettingsAccess();
    const entry = access.data?.sections[section];
    return {
        loading: access.isPending,
        editable: entry?.editable ?? false,
        reason: entry?.reason ?? null,
    };
}

export function useFeature(feature: SettingsFeature) {
    const access = useSettingsAccess();
    const entry = access.data?.features[feature];
    return { entitled: entry?.entitled ?? false, availableIn: entry?.availableIn ?? [], loading: access.isPending };
}

/** "Standard" (the lowest plan that includes the feature). */
export function lowestPlan(availableIn: string[]): string {
    const first = availableIn[0];
    return first ? planLabel(first) : "";
}

/**
 * Lock shown next to a field the current plan does not include: the plan that unlocks it, and for the owner a link to
 * the subscription settings.
 */
export function PlanLock({ feature }: { feature: SettingsFeature }) {
    const { entitled, availableIn, loading } = useFeature(feature);
    const { me } = useSession();
    if (loading || entitled) {
        return null;
    }
    const plan = lowestPlan(availableIn);
    const tag = (
        <Tag icon={<LockOutlined />} color="gold" className="fms-plan-lock">
            {plan}
        </Tag>
    );
    return (
        <Tooltip title={t("settings.lock.tooltip", plan)}>
            {me?.role === "OWNER" ? (
                <Link to="/settings" search={{ tab: "subscription" }} onClick={(e) => e.stopPropagation()}>
                    {tag}
                </Link>
            ) : (
                tag
            )}
        </Tooltip>
    );
}

/** Banner of a section the user cannot change: role, or read-only subscription. */
export function ReadOnlyNotice({ section }: { section: SettingsSection }) {
    const { loading, editable, reason } = useSectionAccess(section);
    if (loading || editable) {
        return null;
    }
    return (
        <Alert
            type="info"
            showIcon
            style={{ marginBottom: 16 }}
            title={reason === "SUBSCRIPTION" ? t("settings.readOnly.subscription") : t("settings.readOnly.role")}
        />
    );
}
