import { useEffect, useState } from "react";
import { Alert, App, Button, Descriptions, Empty, Input, InputNumber, Modal, Space, Switch, Table, Tag, Tooltip, Typography, type TableColumnsType } from "antd";
import { LockOutlined, UnlockOutlined } from "@ant-design/icons";
import { useClose, useClosingHistory, useClosingRows, useReopen } from "../treasury/api";
import type { Closing, ClosingRow, CountLine, CountView, Denomination } from "../treasury/types";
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
                            expandable={{ rowExpandable: (c) => c.count.length > 0, expandedRowRender: (c) => <CountDetail closing={c} /> }}
                            locale={{ emptyText: <Empty description={t("closing.history.empty")} /> }} />
            <CloseModal row={closing} onClose={() => setClosing(null)} />
            <ReasonModal open={reopening !== null} title={t("closing.reopen.title")}
                         text={reopening ? t("closing.reopen.text", reopening.accountName, period(reopening.periodStart, reopening.date)) : ""}
                         okText={t("closing.reopen")} onClose={() => setReopening(null)}
                         onSubmit={(reason) => reopen.mutateAsync({ id: reopening!.id, reason })} />
        </>
    );
}

/**
 * Counted balance of the period; the difference (preview) is recorded on its last day once explained. A cash account
 * is counted note by note and coin by coin (the total is the counted balance); one closing without a count is
 * tolerated, not two in a row. Closing asks for confirmation: it locks the period.
 */
function CloseModal({ row, onClose }: { row: ClosingRow | null; onClose: () => void }) {
    const { message, modal } = App.useApp();
    const close = useClose();
    const [actual, setActual] = useState<number | null>(null);
    const [counting, setCounting] = useState(true);
    const [quantities, setQuantities] = useState<Record<string, number | null>>({});
    const [explanation, setExplanation] = useState("");
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        if (row) {
            setActual(row.expected);
            setCounting(row.countable);
            setQuantities({});
            setExplanation("");
            setError(null);
        }
    }, [row]);

    if (!row) return null;
    const expected = row.expected ?? 0;
    const counted = row.countable && counting;
    const lines: CountLine[] = row.denominations
        .map((d) => ({ ...d, quantity: quantities[key(d)] ?? 0 }))
        .filter((l) => l.quantity > 0);
    const total = lines.reduce((n, l) => n + l.value * l.quantity, 0);
    const balance = counted ? total : actual;
    const difference = balance === null ? 0 : balance - expected;
    const ready = balance !== null && (difference === 0 || explanation.trim() !== "") && (!counted || lines.length > 0);

    const submit = async () => {
        setError(null);
        try {
            const saved = await close.mutateAsync({ accountId: row.accountId, periodEnd: row.periodEnd!, actual: balance,
                explanation: explanation.trim() === "" ? null : explanation, count: counted ? lines : [] });
            void message.success(t("closing.done", saved.accountName, period(saved.periodStart, saved.date)));
            onClose();
        } catch (e) {
            setError(e instanceof ApiError && e.fieldErrors.length > 0
                ? e.fieldErrors.map((f) => t(f.messageKey, ...f.args)).join(" ") : errorMessage(e));
        }
    };

    const confirm = () => {
        modal.confirm({
            title: t("closing.confirm.title", row.accountName),
            content: (
                <Space orientation="vertical" size={4}>
                    <span>{t("closing.confirm.period", period(row.periodStart, row.periodEnd))}</span>
                    <span>{t("closing.confirm.balance", formatMoney(balance, row.currency))}</span>
                    {difference !== 0 && <span>{t("closing.confirm.difference", `${difference > 0 ? "+" : ""}${formatMoney(difference, row.currency)}`)}</span>}
                    {row.countable && !counted && <span>{t("closing.confirm.uncounted")}</span>}
                    <Typography.Text type="secondary">{t("closing.confirm.lock")}</Typography.Text>
                </Space>
            ),
            okText: t("closing.close"),
            cancelText: t("common.cancel"),
            onOk: submit,
        });
    };

    return (
        <Modal open title={t("closing.editor.title", row.accountName)} okText={t("closing.close")} cancelText={t("common.cancel")}
               onCancel={onClose} onOk={confirm} width={row.countable ? 720 : 560} destroyOnHidden
               okButtonProps={{ loading: close.isPending, disabled: !ready }}>
            <Descriptions size="small" column={{ xs: 1, sm: row.countable ? 2 : 1 }} bordered items={[
                { key: "p", label: t("closing.period.title"), children: period(row.periodStart, row.periodEnd) },
                { key: "o", label: t("closing.opening.long"), children: formatMoney(row.opening, row.currency) },
                { key: "i", label: t("closing.inflows"), children: formatMoney(row.inflows, row.currency) },
                { key: "u", label: t("closing.outflows"), children: formatMoney(row.outflows, row.currency) },
                { key: "ti", label: t("closing.transfersIn"), children: formatMoney(row.transfersIn, row.currency) },
                { key: "to", label: t("closing.transfersOut"), children: formatMoney(row.transfersOut, row.currency) },
                { key: "e", label: t("closing.expected"), children: <Typography.Text strong>{formatMoney(expected, row.currency)}</Typography.Text> },
            ]} />
            {row.countable && (
                <div style={{ marginTop: 16 }}>
                    <Space style={{ marginBottom: 8 }} wrap>
                        <Switch checked={counted} disabled={row.countRequired} onChange={setCounting} />
                        <Typography.Text strong>{t("closing.count.toggle")}</Typography.Text>
                    </Space>
                    {row.countRequired
                        ? <Alert type="info" showIcon style={{ marginBottom: 8 }} title={t("closing.count.requiredHint")} />
                        : !counted && <Alert type="warning" showIcon style={{ marginBottom: 8 }} title={t("closing.count.skipHint")} />}
                    {counted && (
                        <div className="fms-count">
                            {(["NOTE", "COIN"] as const).map((kind) => (
                                <div key={kind} className="fms-count__column">
                                    <div className="fms-count__head">
                                        <span>{t(kind === "NOTE" ? "closing.count.notes" : "closing.count.coins")}</span>
                                        <span>{t("closing.count.quantity")}</span>
                                        <span>{t("closing.count.subtotal")}</span>
                                    </div>
                                    {row.denominations.filter((d) => d.kind === kind).map((d) => {
                                        const q = quantities[key(d)] ?? null;
                                        return (
                                            <div key={key(d)} className="fms-count__row">
                                                <span className="fms-nowrap">{formatMoney(d.value, row.currency)}</span>
                                                <InputNumber size="small" min={0} max={1_000_000} precision={0} value={q} style={{ width: "100%" }}
                                                             aria-label={t(kind === "NOTE" ? "closing.count.noteOf" : "closing.count.coinOf", formatMoney(d.value, row.currency))}
                                                             onChange={(v) => setQuantities((all) => ({ ...all, [key(d)]: v }))} />
                                                <span className="fms-count__amount">{q ? formatMoney(d.value * q, row.currency) : ""}</span>
                                            </div>
                                        );
                                    })}
                                </div>
                            ))}
                        </div>
                    )}
                </div>
            )}
            <div style={{ marginTop: 16 }}>
                <Typography.Text strong>{t("closing.actual.long")}</Typography.Text>
                {counted
                    ? <div><Typography.Text strong style={{ fontSize: 18 }}>{formatMoney(total, row.currency)}</Typography.Text>{" "}
                        <Typography.Text type="secondary">{t("closing.count.totalHint")}</Typography.Text></div>
                    : <MoneyInput value={actual} onChange={setActual} />}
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

function key(d: Denomination) {
    return `${d.kind}-${d.value}`;
}

/** Notes and coins of a counted closing, for the history. */
function CountDetail({ closing }: { closing: Closing }) {
    if (closing.count.length === 0) return <Typography.Text type="secondary">{t("closing.count.none")}</Typography.Text>;
    return (
        <Table<CountView> size="small" rowKey={(l) => `${l.kind}-${l.value}`} pagination={false} dataSource={closing.count}
                          style={{ maxWidth: 420 }} columns={[
            { title: t("closing.count.denomination"), key: "d", render: (_, l) =>
                    `${t(l.kind === "NOTE" ? "closing.count.note" : "closing.count.coin")} ${formatMoney(l.value, closing.currency)}` },
            { title: t("closing.count.quantity"), dataIndex: "quantity", align: "right" },
            { title: t("closing.count.subtotal"), dataIndex: "amount", align: "right", render: (v: number) => formatMoney(v, closing.currency) },
        ]} />
    );
}
