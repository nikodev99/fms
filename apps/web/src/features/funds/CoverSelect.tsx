import { App, Select, Tag, Typography } from "antd";
import { LockOutlined } from "@ant-design/icons";
import dayjs from "dayjs";
import { useCoverCategory, useFunds } from "./api";
import { lowestPlan, useFeature, useSectionAccess } from "../settings/access";
import { useSession } from "@/lib/session.ts";
import { errorMessage } from "@/lib/errors.ts";
import { t } from "@/i18n/t.ts";

/** The envelopes of the month, for the owner and the accountant (the others do not read them). */
export function useEnvelopes() {
    const { me } = useSession();
    const reader = me?.role === "OWNER" || me?.role === "ACCOUNTANT";
    const feature = useFeature("fund_accounting");
    const funds = useFunds(dayjs().format("YYYY-MM"), reader && feature.entitled);
    return { reader, feature, funds };
}

/**
 * "Paid by" of an outflow category (Settings › Categories): the envelope that pays it by default, the owner's
 * otherwise. Standard; locked with the plan that unlocks it in Basic. One link per category, also set from the
 * provision (its covered categories) and from the envelopes page.
 */
export function CoverSelect({ categoryId }: { categoryId: number }) {
    const { message } = App.useApp();
    const { reader, feature, funds } = useEnvelopes();
    const { editable } = useSectionAccess("PROVISIONS");
    const cover = useCoverCategory();
    if (!reader) {
        return null;
    }
    if (!feature.entitled) {
        return (
            <Typography.Text type="secondary">
                {t("fund.owner")} <Tag icon={<LockOutlined />} color="gold">{lowestPlan(feature.availableIn)}</Tag>
            </Typography.Text>
        );
    }
    const data = funds.data;
    const current = data?.categories.find((c) => c.id === categoryId)?.fundId ?? null;
    const options = [
        { value: 0, label: t("fund.owner") },
        ...(data?.funds ?? []).filter((f) => f.active && f.kind !== "LOAN").map((f) => ({ value: f.id, label: f.name })),
    ];
    return (
        <Select size="small" style={{ minWidth: 170 }} value={current ?? 0} loading={funds.isPending || cover.isPending}
                disabled={!editable} options={options} onClick={(e) => e.stopPropagation()}
                onChange={(v: number) => {
                    cover.mutate({ categoryId, fundId: v === 0 ? null : v }, {
                        onSuccess: () => void message.success(t("fund.cover.saved")),
                        onError: (e) => void message.error(errorMessage(e)),
                    });
                }} />
    );
}
