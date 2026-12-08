import { useEffect, useState } from "react";
import { Alert, App, Button, Descriptions, Empty, Input, Modal, Space, Table, Tag, Tooltip, Typography, type TableColumnsType } from "antd";
import { LockOutlined, UnlockOutlined } from "@ant-design/icons";
import { useClose, useClosingHistory, useClosingRows, useReopen } from "../treasury/api";
import type { Closing, ClosingRow } from "../treasury/types";
import { Amount } from "@/components/finance/Amount";
import { Kpi, Kpis } from "@/components/finance/Kpi";
import { ReasonModal } from "@/components/finance/ReasonModal";
import { MoneyInput } from "@/components/inputs";
import { useModuleAccess } from "@/components/fleet/access";
import { ApiError } from "@/lib/api";
import { errorMessage } from "@/lib/errors";
import { formatDate, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

function period(start: string | null, end: string | null) {
    if (!start || !end) return t("common.none");
    return start === end ? formatDate(start) : t("closing.period", formatDate(start), formatDate(end));
}

/**
 * Closings (desktop ClosingScreen): each account's next period, its figures, the counted balance. Periods are closed
 * in order; a closing locks the account; only the last one is reopened (owner).
 */
export function ClosingTab() {
    const rows = useClosingRows();
    const history = useClosingHistory();
    const cash = useModuleAccess("CASH");
    const control = useModuleAccess("TREASURY_CONTROL");
    const reopen = useReopen();
    const [closing, setClosing] = useState<ClosingRow | null>(null);
    const [reopening, setReopening] = useState<Closing | null>(null);
    const list = rows.data ?? [];
    const due = list.filter((r) => r.state === "DUE").length;
    const late = list.reduce((n, r) => n + r.late, 0);

    const columns: TableColumnsType<ClosingRow> = [
        { title: t("closing.account"), dataIndex: "accountName", render: (v: string) => <Typography.Text strong>{v}</Typography.Text> },
        { title: t("closing.periodColumn"), key: "period", render: (_, r) => (
                <Space orientation="vertical" size={0}>
                    <span>{period(r.periodStart, r.periodEnd)}</span>
                    <Space size={4}>
                        {r.state === "NOT_STARTED" && <Tag>{t("closing.state.notStarted")}</Tag>}
                        {r.state === "RUNNING" && <Tag color="blue">{t("closing.state.running")}</Tag>}
                        {r.state === "DUE" && <Tag color="gold">{t("closing.state.due")}</Tag>}
                        {r.late > 0 && <Tag color="red">{t("closing.state.late", r.late)}</Tag>}
                        {r.pendingPoints > 0 && <Tag color="orange">{t("closing.pendingPoints", r.pendingPoints)}</Tag>}
                    </Space>
                </Space>
            ) },
        { title: t("closing.opening"), dataIndex: "opening", align: "right", className: "fms-nowrap",
            render: (v: number | null, r) => (v === null ? t("common.none") : formatMoney(v, r.currency)) },
        { title: t("closing.inflows"), dataIndex: "inflows", align: "right", className: "fms-nowrap",
            render: (v: number | null, r) => (v === null ? t("common.none") : formatMoney(v, r.currency)) },
        { title: t("closing.outflows"), dataIndex: "outflows", align: "right", className: "fms-nowrap",
            render: (v: number | null, r) => (v === null ? t("common.none") : formatMoney(v, r.currency)) },
        { title: t("closing.transfers"), key: "transfers", align: "right", className: "fms-nowrap", render: (_, r) => (r.transfersIn === null ? t("common.none") : (
                <Space orientation="vertical" size={0}>
                    <span>+{formatMoney(r.transfersIn, r.currency)}</span>
                    <span>−{formatMoney(r.transfersOut ?? 0, r.currency)}</span>
                </Space>
            )) },
        { title: t("closing.expected"), dataIndex: "expected", align: "right", className: "fms-nowrap",
            render: (v: number | null, r) => (v === null ? t("common.none") : <Typography.Text strong>{formatMoney(v, r.currency)}</Typography.Text>) },
        { title: t("closing.lastClosing"), key: "last", render: (_, r) => (r.last ? (
                <Space orientation="vertical" size={0}>
                    <span>{formatDate(r.last.date)}</span>
                    {r.last.difference !== 0 && <Amount value={r.last.difference} currency={r.currency} signed />}
                </Space>
            ) : t("common.none")) },
        { title: "", key: "actions", align: "right", className: "fms-nowrap", render: (_, r) => (
                <Space>
                    {cash.editable && r.state === "DUE" && (r.pendingPoints > 0 ? (
                        <Tooltip title={t("closing.pointsFirst")}>
                            <Button type="primary" size="small" icon={<LockOutlined />} disabled>{t("closing.close")}</Button>
                        </Tooltip>
                    ) : (
                        <Button type="primary" size="small" icon={<LockOutlined />} onClick={() => setClosing(r)}>{t("closing.close")}</Button>
                    ))}
                    {control.editable && r.last?.canReopen && (
                        <Button size="small" icon={<UnlockOutlined />} onClick={() => setReopening(r.last)}>{t("closing.reopen")}</Button>
                    )}
                </Space>
            ) },
    ];

    const historyColumns: TableColumnsType<Closing> = [
        { title: t("closing.account"), dataIndex: "accountName" },
        { title: t("closing.period.title"), key: "period", render: (_, c) => period(c.periodStart, c.date) },
        { title: t("closing.expected"), dataIndex: "expected", align: "right", className: "fms-nowrap", render: (v: number, c) => formatMoney(v, c.currency) },
        { title: t("closing.actual"), dataIndex: "actual", align: "right", className: "fms-nowrap", render: (v: number, c) => formatMoney(v, c.currency) },
        { title: t("closing.difference"), dataIndex: "difference", align: "right", className: "fms-nowrap",
            render: (v: number, c) => <Amount value={v} currency={c.currency} signed /> },
        { title: t("closing.explanation"), dataIndex: "explanation", render: (v: string | null) => v ?? t("common.none") },
        { title: t("closing.cashier"), dataIndex: "cashier" },
        { title: t("closing.status"), dataIndex: "status", render: (s: Closing["status"], c) => (
                <Tag color={s === "CLOSED" ? "green" : "default"} title={c.reopenReason ?? undefined}>{t(`enum.ClosingStatus.${s}`)}</Tag>
            ) },
    ];

    return (
        <>
            <Kpis>
                <Kpi label={t("closing.kpi.due")} value={due} caption={t("closing.kpi.due.caption", list.length)}
                     tone={due > 0 ? "warning" : undefined} />
                <Kpi label={t("closing.kpi.late")} value={late} caption={t("closing.kpi.late.caption")} tone={late > 0 ? "negative" : undefined} />
            </Kpis>
            <Typography.Paragraph type="secondary">{t("closing.hint")}</Typography.Paragraph>
            {rows.error ? <Alert type="error" showIcon title={errorMessage(rows.error)} /> : (
                <Table<ClosingRow> rowKey="accountId" size="middle" columns={columns} dataSource={list}
                                   loading={rows.isPending || rows.isFetching} pagination={false} scroll={{ x: 1100 }}
                                   locale={{ emptyText: <Empty description={t("closing.empty.text")} /> }} />
            )}
            <div className="fms-form-section" style={{ marginTop: 24 }}>{t("closing.history")}</div>
            <Table<Closing> rowKey="id" size="small" columns={historyColumns} dataSource={history.data ?? []}
                            loading={history.isPending} pagination={{ pageSize: 10, hideOnSinglePage: true }} scroll={{ x: 1000 }}
                            rowClassName={(c) => (c.status === "REOPENED" ? "fms-row-muted" : "")}
                            locale={{ emptyText: <Empty description={t("closing.history.empty")} /> }} />
            <CloseModal row={closing} onClose={() => setClosing(null)} />
            <ReasonModal open={reopening !== null} title={t("closing.reopen.title")}
                         text={reopening ? t("closing.reopen.text", reopening.accountName, period(reopening.periodStart, reopening.date)) : ""}
                         okText={t("closing.reopen")} onClose={() => setReopening(null)}
                         onSubmit={(reason) => reopen.mutateAsync({ id: reopening!.id, reason })} />
        </>
    );
}

/** Counted balance of the period; the difference (preview) is recorded on its last day once explained. */
function CloseModal({ row, onClose }: { row: ClosingRow | null; onClose: () => void }) {
    const { message } = App.useApp();
    const close = useClose();
    const [actual, setActual] = useState<number | null>(null);
    const [explanation, setExplanation] = useState("");
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        if (row) {
            setActual(row.expected);
            setExplanation("");
            setError(null);
        }
    }, [row]);

    if (!row) return null;
    const expected = row.expected ?? 0;
    const difference = actual === null ? 0 : actual - expected;

    const submit = async () => {
        setError(null);
        try {
            const saved = await close.mutateAsync({ accountId: row.accountId, periodEnd: row.periodEnd!, actual,
                explanation: explanation.trim() === "" ? null : explanation });
            void message.success(t("closing.done", saved.accountName, period(saved.periodStart, saved.date)));
            onClose();
        } catch (e) {
            setError(e instanceof ApiError && e.fieldErrors.length > 0
                ? e.fieldErrors.map((f) => t(f.messageKey, ...f.args)).join(" ") : errorMessage(e));
        }
    };

    return (
        <Modal open title={t("closing.editor.title", row.accountName)} okText={t("closing.close")} cancelText={t("common.cancel")}
               onCancel={onClose} onOk={() => void submit()} width={560} destroyOnHidden
               okButtonProps={{ loading: close.isPending, disabled: actual === null || (difference !== 0 && explanation.trim() === "") }}>
            <Descriptions size="small" column={1} bordered items={[
                { key: "p", label: t("closing.period.title"), children: period(row.periodStart, row.periodEnd) },
                { key: "o", label: t("closing.opening.long"), children: formatMoney(row.opening, row.currency) },
                { key: "i", label: t("closing.inflows"), children: formatMoney(row.inflows, row.currency) },
                { key: "u", label: t("closing.outflows"), children: formatMoney(row.outflows, row.currency) },
                { key: "ti", label: t("closing.transfersIn"), children: formatMoney(row.transfersIn, row.currency) },
                { key: "to", label: t("closing.transfersOut"), children: formatMoney(row.transfersOut, row.currency) },
                { key: "e", label: t("closing.expected"), children: <Typography.Text strong>{formatMoney(expected, row.currency)}</Typography.Text> },
            ]} />
            <div style={{ marginTop: 16 }}>
                <Typography.Text strong>{t("closing.actual.long")}</Typography.Text>
                <MoneyInput value={actual} onChange={setActual} />
                <Typography.Text type="secondary">{t("closing.differencePreview", "")}</Typography.Text>{" "}
                <Amount value={difference} currency={row.currency} signed />
            </div>
            {difference !== 0 && (
                <div style={{ marginTop: 12 }}>
                    <Typography.Text strong>{t("closing.explanation")}</Typography.Text>
                    <Input.TextArea rows={2} maxLength={300} showCount value={explanation} onChange={(e) => setExplanation(e.target.value)} />
                    <Typography.Text type="secondary">{t("closing.explanation.help")}</Typography.Text>
                </div>
            )}
            <Alert type="warning" showIcon style={{ marginTop: 12 }} title={t("closing.lockWarning")} />
            {error && <Alert type="error" showIcon style={{ marginTop: 12 }} title={error} />}
        </Modal>
    );
}
