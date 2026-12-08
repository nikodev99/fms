import { useState } from "react";
import { Alert, Button, Empty, Select, Space, Table, Tag, Tooltip, Typography, type TableColumnsType } from "antd";
import { PlusOutlined, RollbackOutlined } from "@ant-design/icons";
import { useAccounts, useReverseTransaction, useTransactions } from "./api";
import type { Direction, Transaction } from "./types";
import { TransactionDrawer } from "./TransactionDrawer";
import { Kpi, Kpis } from "@/components/finance/Kpi";
import { Amount } from "@/components/finance/Amount";
import { PeriodPicker, thisMonth, type PeriodValue } from "@/components/finance/PeriodPicker";
import { ReasonModal } from "@/components/finance/ReasonModal";
import { ModuleReadOnlyNotice, useModuleAccess } from "@/components/fleet/access";
import { errorMessage } from "@/lib/errors";
import { formatDate, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

function state(x: Transaction) {
    if (x.reversalOfId !== null) return <Tag color="purple">{t("transaction.state.reversal")}</Tag>;
    if (x.reversedById !== null) return <Tag>{t("transaction.state.reversed")}</Tag>;
    return <Tag color="green">{t("transaction.state.valid")}</Tag>;
}

/**
 * Transactions: the single cash ledger of a period (collections, transfers, payments and direct entries). A recorded
 * transaction is never changed: the owner reverses it (an opposite entry dated today, both stay visible).
 */
export function TransactionsPage() {
    const treasury = useModuleAccess("TREASURY");
    const control = useModuleAccess("TREASURY_CONTROL");
    const [period, setPeriod] = useState<PeriodValue>(thisMonth());
    const [accountId, setAccountId] = useState<number | undefined>();
    const [direction, setDirection] = useState<Direction | undefined>();
    const transactions = useTransactions({ ...period, accountId, direction });
    const accounts = useAccounts();
    const reverse = useReverseTransaction();
    const [creating, setCreating] = useState(false);
    const [reversing, setReversing] = useState<Transaction | null>(null);
    const rows = transactions.data?.rows ?? [];
    const currency = transactions.data?.currency ?? accounts.data?.currency ?? "XAF";
    const totals = { inflows: transactions.data?.inflows ?? 0, outflows: transactions.data?.outflows ?? 0,
        net: transactions.data?.net ?? 0 };

    const columns: TableColumnsType<Transaction> = [
        { title: t("transaction.date"), dataIndex: "date", render: (v: string) => formatDate(v), width: 110 },
        { title: t("transaction.category"), key: "category", render: (_, x) => (
                <Space orientation="vertical" size={0}>
                    <Typography.Text>{x.categoryName}</Typography.Text>
                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>{t(`enum.TransactionSource.${x.source}`)}</Typography.Text>
                </Space>
            ) },
        { title: t("transaction.label"), key: "label", render: (_, x) => (
                <Space orientation="vertical" size={0}>
                    <Typography.Text>{x.label ?? t("common.none")}</Typography.Text>
                    {(x.registration || x.driverName || x.reference) && (
                        <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                            {[x.registration, x.driverName, x.reference].filter(Boolean).join(" · ")}
                        </Typography.Text>
                    )}
                </Space>
            ) },
        { title: t("transaction.account"), dataIndex: "accountName" },
        { title: t("transaction.amount"), key: "amount", align: "right", render: (_, x) => (
                <Amount value={x.direction === "INFLOW" ? x.amount : -x.amount} currency={x.currency} signed
                        strike={x.reversedById !== null} />
            ) },
        { title: t("transaction.state"), key: "state", render: (_, x) => state(x) },
        { title: "", key: "actions", align: "right", render: (_, x) => {
                if (!control.editable || x.reversalOfId !== null || x.reversedById !== null) return null;
                return x.reversalRefusal ? (
                    <Tooltip title={t(x.reversalRefusal)}><Button size="small" icon={<RollbackOutlined />} disabled /></Tooltip>
                ) : (
                    <Button size="small" icon={<RollbackOutlined />} onClick={() => setReversing(x)}>{t("transaction.reverse")}</Button>
                );
            } },
    ];

    return (
        <div className="fms-panel">
            <ModuleReadOnlyNotice area="TREASURY" />
            <Kpis>
                <Kpi label={t("transactions.kpi.inflows")} value={formatMoney(totals.inflows, currency)} tone="positive" />
                <Kpi label={t("transactions.kpi.outflows")} value={formatMoney(totals.outflows, currency)} tone="negative" />
                <Kpi label={t("transactions.kpi.net")} value={formatMoney(totals.net, currency)}
                     caption={t("transactions.kpi.net.caption")} tone={totals.net < 0 ? "negative" : undefined} />
            </Kpis>
            <div className="fms-toolbar">
                <Space wrap>
                    <PeriodPicker value={period} onChange={setPeriod} />
                    <Select allowClear placeholder={t("transactions.filter.allAccounts")} style={{ minWidth: 200 }} value={accountId}
                            onChange={setAccountId} options={(accounts.data?.accounts ?? []).map((a) => ({ value: a.id, label: a.name }))} />
                    <Select allowClear placeholder={t("transactions.filter.allDirections")} style={{ minWidth: 170 }}
                            value={direction} onChange={setDirection} options={[
                        { value: "INFLOW", label: t("enum.TransactionDirection.INFLOW") },
                        { value: "OUTFLOW", label: t("enum.TransactionDirection.OUTFLOW") },
                    ]} />
                    <Typography.Text type="secondary">{t("transactions.count", rows.length)}</Typography.Text>
                </Space>
                {treasury.editable && (
                    <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreating(true)}>{t("transaction.create")}</Button>
                )}
            </div>
            {transactions.error ? <Alert type="error" showIcon title={errorMessage(transactions.error)} /> : (
                <Table<Transaction> rowKey="id" size="middle" columns={columns} dataSource={rows}
                                    loading={transactions.isPending || transactions.isFetching} pagination={{ pageSize: 50, hideOnSinglePage: true }}
                                    scroll={{ x: 1000 }} rowClassName={(x) => (x.reversedById !== null || x.reversalOfId !== null ? "fms-row-muted" : "")}
                                    locale={{ emptyText: <Empty description={t("transactions.empty.text")} /> }} />
            )}
            <TransactionDrawer open={creating} onClose={() => setCreating(false)} />
            <ReasonModal open={reversing !== null} title={t("transaction.reverse.title")}
                         text={reversing && reversing.source !== "MANUAL"
                             ? t("transaction.reverse.textModule", t(`enum.TransactionSource.${reversing.source}`))
                             : t("transaction.reverse.text")}
                         okText={t("transaction.reverse")} onClose={() => setReversing(null)}
                         onSubmit={(reason) => reverse.mutateAsync({ id: reversing!.id, reason })} />
        </div>
    );
}
