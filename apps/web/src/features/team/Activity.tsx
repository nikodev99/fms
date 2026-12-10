import { Empty, Table, Tag, Typography } from "antd";
import type { Activity } from "./types";
import { formatDateTime } from "@/lib/format.ts";
import { t } from "@/i18n/t.ts";

const WARNING = new Set(["LOGIN_FAILED", "ACCOUNT_LOCKED", "LOGIN_CODE_FAILED", "SESSION_REUSE_DETECTED"]);

/** Readable details of an event (stored as JSON by the server): address, role, previous and new values. */
export function activityDetail(a: Activity): string {
    if (!a.detail) return "";
    let d: Record<string, unknown>;
    try {
        d = JSON.parse(a.detail) as Record<string, unknown>;
    } catch {
        return "";
    }
    const role = (v: unknown) => (typeof v === "string" && t(`enum.Role.${v}`) !== `enum.Role.${v}` ? t(`enum.Role.${v}`) : String(v));
    const parts: string[] = [];
    if (d["email"]) parts.push(String(d["email"]));
    if (d["role"]) parts.push(role(d["role"]));
    if (d["from"] !== undefined && d["to"] !== undefined) parts.push(`${role(d["from"])} → ${role(d["to"])}`);
    else if (d["to"] !== undefined) parts.push(String(d["to"]));
    if (typeof d["devices"] === "number") parts.push(t("activity.devices", d["devices"]));
    return parts.join(" · ");
}

/** Security trail: sign-ins, changes of the account, team changes. */
export function ActivityTable({ rows, loading, showUser }: { rows: Activity[]; loading: boolean; showUser?: boolean }) {
    return (
        <Table<Activity> rowKey="id" size="small" loading={loading} dataSource={rows} scroll={{ x: 720 }}
                         pagination={{ pageSize: 15, hideOnSinglePage: true, showSizeChanger: false }}
                         locale={{ emptyText: <Empty description={t("activity.empty")} /> }}
                         columns={[
                             { title: t("activity.when"), dataIndex: "occurredAt", width: 150, className: "fms-nowrap",
                                 render: (v: string) => formatDateTime(v) },
                             ...(showUser ? [{ title: t("activity.user"), dataIndex: "userName", render: (v: string | null) => v ?? "—" }] : []),
                             { title: t("activity.event"), dataIndex: "event", render: (v: string, a) => (
                                     <span>
            {WARNING.has(v) ? <Tag color="orange">{t(`enum.SecurityEvent.${v}`)}</Tag> : t(`enum.SecurityEvent.${v}`)}
                                         {activityDetail(a) && <Typography.Text type="secondary"> · {activityDetail(a)}</Typography.Text>}
          </span>
                                 ) },
                             { title: t("activity.device"), dataIndex: "device", render: (v: string | null) => v ?? "—" },
                             { title: t("activity.ip"), dataIndex: "ipAddress", className: "fms-nowrap", render: (v: string | null) => v ?? "—" },
                         ]} />
    );
}
