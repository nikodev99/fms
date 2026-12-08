import { useMemo, useState } from "react";
import { Alert, Button, Empty, Input, Select, Space, Table, Tag, Typography, type TableColumnsType } from "antd";
import { PaperClipOutlined, PlusOutlined } from "@ant-design/icons";
import { getRouteApi } from "@tanstack/react-router";
import { useCompliance } from "./api.ts";
import { DOCUMENT_STATUSES, DOCUMENT_STATUS_COLORS, type ComplianceRow, type DocumentStatus } from "./types";
import { DocumentDrawer, type DocumentTarget } from "./DocumentDrawer";
import type { DocumentSubject } from "../settings/api";
import { ModuleReadOnlyNotice, useModuleAccess } from "@/components/fleet/access";
import { formatDate } from "@/lib/format";
import { errorMessage } from "@/lib/errors";
import { t } from "@/i18n/t";

const route = getRouteApi("/app/documents");

function expiry(r: ComplianceRow): string {
    const d = r.document;
    if (!d) {
        return t("document.status.missingShort");
    }
    if (!d.expiresOn) {
        return t("document.noExpiry");
    }
    if (r.daysLeft === null) {
        return formatDate(d.expiresOn);
    }
    return r.daysLeft < 0 ? t("document.expiredSince", formatDate(d.expiresOn), -r.daysLeft)
        : t("document.expiresIn", formatDate(d.expiresOn), r.daysLeft);
}

const columns: TableColumnsType<ComplianceRow> = [
    {
        title: t("document.owner"),
        key: "owner",
        render: (_, r) => (
            <Space orientation="vertical" size={0}>
                <Typography.Text strong>{r.ownerLabel}</Typography.Text>
                <Typography.Text type="secondary">
                    {t(`enum.DocumentSubject.${r.subject}`)}{r.subject === "DRIVER" && r.vehicleLabel ? ` · ${r.vehicleLabel}` : ""}
                </Typography.Text>
            </Space>
        ),
    },
    {
        title: t("document.type"),
        key: "type",
        render: (_, r) => <>{r.typeName} {r.mandatory && <Tag>{t("document.mandatory")}</Tag>}</>,
    },
    { title: t("document.number"), key: "number", render: (_, r) => r.document?.number ?? t("common.none") },
    { title: t("document.expiresOn"), key: "expiry", render: (_, r) => expiry(r) },
    {
        title: t("document.status"),
        dataIndex: "status",
        render: (s: DocumentStatus, r) => (
            <Tag color={DOCUMENT_STATUS_COLORS[s]}>{t(`enum.DocumentStatus.${s}`)}{s === "EXPIRED" && !r.ownerInService ? ` · ${t("document.notInService")}` : ""}</Tag>
        ),
    },
    {
        title: <PaperClipOutlined aria-label={t("document.files")} />,
        key: "files",
        align: "center",
        render: (_, r) => (r.document?.files.length ? r.document.files.length : ""),
    },
];

/** Documents module: compliance of every vehicle in the fleet and every driver (desktop DocumentsScreen). */
export function DocumentsPage() {
    const search = route.useSearch();
    const navigate = route.useNavigate();
    const { editable } = useModuleAccess();
    const [text, setText] = useState("");
    const [target, setTarget] = useState<DocumentTarget | null>(null);
    const compliance = useCompliance();

    const rows = useMemo(() => {
        const q = text.trim().toLowerCase();
        return (compliance.data ?? [])
            .filter((r) => !search.status || r.status === search.status)
            .filter((r) => !search.subject || r.subject === search.subject)
            .filter((r) => !search.attention || r.status !== "VALID")
            .filter((r) => !q || r.ownerLabel.toLowerCase().includes(q) || r.typeName.toLowerCase().includes(q)
                || r.vehicleLabel.toLowerCase().includes(q) || (r.document?.number ?? "").toLowerCase().includes(q));
    }, [compliance.data, search, text]);
    const attentionCount = (compliance.data ?? []).filter((r) => r.status !== "VALID").length;

    const open = (r: ComplianceRow) => setTarget(r.document ? { mode: "edit", row: r, document: r.document } : { mode: "create", row: r });

    return (
        <div className="fms-panel">
            <ModuleReadOnlyNotice />
            <div className="fms-toolbar">
                <Space wrap>
                    <Input.Search allowClear placeholder={t("common.search")} value={text} onChange={(e) => setText(e.target.value)} style={{ width: 240 }} />
                    <Select<DocumentSubject | undefined>
                        allowClear
                        placeholder={t("document.allSubjects")}
                        value={search.subject}
                        onChange={(subject) => void navigate({ to: "/documents", search: { ...search, subject } })}
                        options={(["VEHICLE", "DRIVER"] as const).map((s) => ({ value: s, label: t(`enum.DocumentSubject.${s}`) }))}
                        style={{ width: 160 }}
                    />
                    <Select<DocumentStatus | undefined>
                        allowClear
                        placeholder={t("common.allStatuses")}
                        value={search.status}
                        onChange={(status) => void navigate({ to: "/documents", search: { ...search, status } })}
                        options={DOCUMENT_STATUSES.map((s) => ({ value: s, label: t(`enum.DocumentStatus.${s}`) }))}
                        style={{ width: 170 }}
                    />
                    <Button type={search.attention ? "primary" : "default"} ghost={Boolean(search.attention)}
                            onClick={() => void navigate({ to: "/documents", search: { ...search, attention: search.attention ? undefined : true } })}>
                        {t("document.filter.attention", attentionCount)}
                    </Button>
                </Space>
                {editable && (
                    <Button type="primary" icon={<PlusOutlined />} onClick={() => setTarget({ mode: "create", row: null })}>
                        {t("document.create")}
                    </Button>
                )}
            </div>
            {compliance.error ? (
                <Alert type="error" showIcon title={errorMessage(compliance.error)}
                       action={<Button onClick={() => void compliance.refetch()}>{t("common.retry")}</Button>} />
            ) : (
                <Table<ComplianceRow>
                    rowKey="key"
                    size="middle"
                    columns={columns}
                    dataSource={rows}
                    loading={compliance.isPending || compliance.isFetching}
                    pagination={{ pageSize: 50, hideOnSinglePage: true }}
                    scroll={{ x: 900 }}
                    onRow={(r) => ({ onClick: () => open(r), style: { cursor: "pointer" } })}
                    locale={{ emptyText: <Empty description={t("document.list.empty")} /> }}
                />
            )}
            <DocumentDrawer target={target} onClose={() => setTarget(null)} onChange={setTarget} />
        </div>
    );
}
