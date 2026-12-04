import { Tag, Tooltip } from "antd";
import dayjs from "dayjs";
import { useCurrentSubscription, type CurrentSubscription } from "@/features/onboarding/api.ts";
import { t } from "@/i18n/t.ts";

const COLORS: Record<CurrentSubscription["status"], string> = {
    TRIALING: "processing",
    ACTIVE: "success",
    GRACE: "warning",
    EXPIRED: "error",
    CANCELLED: "default",
};

export function SubscriptionBadge() {
    const { data } = useCurrentSubscription();
    if (!data) {
        return null;
    }
    const daysLeft = data.trialEndsAt ? Math.max(0, Math.ceil(dayjs(data.trialEndsAt).diff(dayjs(), "day", true))) : 0;
    const label = t(`subscription.${data.status}`, data.planName, daysLeft);
    const until = data.status === "TRIALING" ? data.trialEndsAt : data.currentPeriodEnd;
    return (
        <Tooltip title={until ? dayjs(until).format("DD/MM/YYYY HH:mm") : undefined}>
            <Tag color={COLORS[data.status]} style={{ marginInlineEnd: 0 }}>
                {label}
            </Tag>
        </Tooltip>
    );
}
