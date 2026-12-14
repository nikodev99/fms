import type { MouseEvent } from "react";
import { App, Select, Space, Tag, Tooltip, Typography } from "antd";
import { LockOutlined } from "@ant-design/icons";
import dayjs from "dayjs";
import { useCoverCategory, useFunds } from "./api";
import { lowestPlan, useFeature, useSectionAccess } from "../settings/access";
import { useSession } from "@/lib/session";
import { errorMessage } from "@/lib/errors";
import { t } from "@/i18n/t";

/** The owner's GL number, before the overview is loaded (the server sends it: FundNumbers.OWNER). */
export const OWNER_GL = "10400";

/** "42200 · Salaires". */
export const glLabel = (number: string, name: string) => `${number} · ${name}`;

/** The envelopes of the month, for the owner and the accountant (the others do not read them). */
export function useEnvelopes() {
    const { me } = useSession();
    const reader = me?.role === "OWNER" || me?.role === "ACCOUNTANT";
    const feature = useFeature("fund_accounting");
    const funds = useFunds(dayjs().format("YYYY-MM"), reader && feature.entitled);
    return { reader, feature, funds };
}

/** Clicks inside the select (its drop-down too: React bubbles through portals) never reach the table row. */
const stop = (e: MouseEvent) => e.stopPropagation();

interface GlSelectProps {
    /** The category whose GL is shown and changed at once; null = a category not created yet (see {@link value}). */
    categoryId: number | null;
    /** Category not created yet: the GL chosen (0 = the owner's), applied after the creation. */
    value?: number;
    onChange?: (fundId: number) => void;
    /** Full width with the name (drawer); otherwise the number only (table cell, the name in the tooltip). */
    block?: boolean;
}

/**
 * GL of an outflow category (Settings › Categories, ADR SaaS-011): the envelope that pays it by default, shown by its
 * number; the owner's (10400) otherwise. System categories included. Standard; in Basic the owner's GL, locked with
 * the plan that unlocks the others. Also set from a provision (its covered categories).
 */
export function CoverSelect({ categoryId, value, onChange, block }: GlSelectProps) {
    const { message } = App.useApp();
    const { reader, feature, funds } = useEnvelopes();
    const { editable } = useSectionAccess("PROVISIONS");
    const cover = useCoverCategory();
    if (!reader) {
        return null;
    }
    const ownerNumber = funds.data?.ownerNumber ?? OWNER_GL;
    if (!feature.entitled) {
        return (
            <Space size={4} onClick={stop}>
                <Tooltip title={t("fund.owner")}><Typography.Text>{ownerNumber}</Typography.Text></Tooltip>
                <Tag icon={<LockOutlined />} color="gold">{lowestPlan(feature.availableIn)}</Tag>
            </Space>
        );
    }
    const data = funds.data;
    const linked = categoryId === null ? value ?? 0
        : data?.categories.find((c) => c.id === categoryId)?.fundId ?? 0;
    const envelopes = (data?.funds ?? []).filter((f) => f.active && f.kind !== "LOAN");
    const options = [
        { value: 0, number: ownerNumber, label: glLabel(ownerNumber, t("fund.owner")) },
        ...envelopes.map((f) => ({ value: f.id, number: f.number, label: glLabel(f.number, f.name) })),
    ];
    const current = options.find((o) => o.value === linked);
    const select = (
        <Select<number> size={block ? "middle" : "small"} style={block ? { width: "100%" } : { minWidth: 96 }}
                        value={linked} loading={funds.isPending || cover.isPending} disabled={!editable} options={options}
                        popupMatchSelectWidth={false} showSearch={block}
                        labelRender={(o) => (block ? current?.label ?? o.label : current?.number ?? o.label)}
                        onChange={(v) => {
                            if (categoryId === null) {
                                onChange?.(v);
                                return;
                            }
                            cover.mutate({ categoryId, fundId: v === 0 ? null : v }, {
                                onSuccess: () => void message.success(t("fund.cover.saved")),
                                onError: (e) => void message.error(errorMessage(e)),
                            });
                        }} />
    );
    return (
        <span onClick={stop} style={block ? { display: "block" } : undefined}>
      {block ? select : <Tooltip title={current?.label}>{select}</Tooltip>}
    </span>
    );
}
