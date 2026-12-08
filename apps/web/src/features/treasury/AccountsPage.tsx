import { useState } from "react";
import { Alert, Button, Empty, Space, Table, Tabs, Tag, Typography, type TableColumnsType } from "antd";
import { PlusOutlined, RollbackOutlined } from "@ant-design/icons";
import { getRouteApi } from "@tanstack/react-router";
import { useAccounts, useReverseTransfer, useTransfers } from "./api.ts";
import type { Account, Transfer } from "./types";
import { AccountDrawer } from "./AccountDrawer";
import { TransferDrawer } from "./TransferDrawer";
import { Kpi, Kpis } from "@/components/finance/Kpi";
import { Amount } from "@/components/finance/Amount";
import { PeriodPicker, thisMonth, type PeriodValue } from "@/components/finance/PeriodPicker";
import { ReasonModal } from "@/components/finance/ReasonModal";
import { ModuleReadOnlyNotice, useModuleAccess } from "@/components/fleet/access";
import { useSettingsForm } from "../settings/api";
import { errorMessage } from "@/lib/errors";
import { formatDate, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

const route = getRouteApi("/app/accounts");

type Editing = { mode: "closed" } | { mode: "create" } | { mode: "edit"; item: Account };

/** Finances › Accounts: balances by account, consolidated cash, internal transfers (desktop AccountsModuleScreen). */
export function AccountsPage() {
    const search = route.useSearch();
    const navigate = route.useNavigate();
    const tab = search.tab ?? "list";
    const control = useModuleAccess("TREASURY_CONTROL");
    const treasury = useModuleAccess("TREASURY");
    const accounts = useAccounts();
    const operations = useSettingsForm<{ startDate: string | null }>("operations");
    const [editing, setEditing] = useState<Editing>({ mode: "closed" });
    const [period, setPeriod] = useState<PeriodValue>(thisMonth());
    const transfers = useTransfers(period);
    const reverse = useReverseTransfer();
    const [transferOpen, setTransferOpen] = useState(false);
    const [reversing, setReversing] = useState<Transfer | null>(null);
    const list = accounts.data?.accounts ?? [];
    const currency = accounts.data?.currency ?? "XAF";
    const included = list.filter((a) => a.includedInConsolidated && a.active).length;

    const accountColumns: TableColumnsType<Account> = [
        { title: t("account.name"), dataIndex: "name", render: (v: string, a) => (
                <Space size={6}>
                    <Typography.Text strong>{v}</Typography.Text>
                    {!a.active && <Tag>{t("account.inactive")}</Tag>}
                    {!a.includedInConsolidated && <Tag>{t("account.notConsolidated")}</Tag>}
                </Space>
            ) },
        { title: t("account.type"), dataIndex: "type", render: (v: Account["type"]) => t(`enum.AccountType.${v}`) },
        { title: t("account.openingDate.short"), dataIndex: "openingDate", render: (v: string) => formatDate(v) },
        { title: t("account.openingBalance"), dataIndex: "openingBalance", align: "right",
            render: (v: number, a) => formatMoney(v, a.currency) },
        { title: t("account.lockedThrough"), dataIndex: "lockedThrough", render: (v: string | null) => (v ? formatDate(v) : t("common.none")) },
        { title: t("account.balance"), dataIndex: "balance", align: "right",
            render: (v: number, a) => <Typography.Text strong type={v < 0 ? "danger" : undefined}>{formatMoney(v, a.currency)}</Typography.Text> },
    ];

    const transferColumns: TableColumnsType<Transfer> = [
        { title: t("transfer.date"), dataIndex: "date", render: (v: string) => formatDate(v) },
        { title: t("transfer.from"), dataIndex: "fromAccountName" },
        { title: t("transfer.to"), dataIndex: "toAccountName" },
        { title: t("transfer.amount"), dataIndex: "amount", align: "right",
            render: (v: number, x) => <Amount value={v} currency={x.currency} strike={x.status === "REVERSED"} /> },
        { title: t("transfer.fee"), dataIndex: "fee", align: "right",
            render: (v: number | null, x) => (v ? formatMoney(v, x.currency) : t("common.none")) },
        { title: t("transfer.label"), key: "label", render: (_, x) => x.label ?? x.reference ?? t("common.none") },
        { title: t("transfer.status"), dataIndex: "status", render: (s: Transfer["status"], x) => (
                <Tag color={s === "REVERSED" ? "default" : "green"} title={x.reversalReason ?? undefined}>{t(`enum.TransferStatus.${s}`)}</Tag>
            ) },
        { title: "", key: "actions", align: "right", render: (_, x) => control.editable && x.status === "VALID" && (
                <Button size="small" icon={<RollbackOutlined />} onClick={() => setReversing(x)}>{t("transfer.reverse")}</Button>
            ) },
    ];

    const items = [
        {
            key: "list",
            label: t("accounts.tab.list"),
            children: (
                <>
                    <Kpis>
                        <Kpi label={t("accounts.kpi.consolidated")} value={formatMoney(accounts.data?.consolidated ?? 0, currency)}
                             caption={t("accounts.kpi.consolidated.caption", included)}
                             tone={(accounts.data?.consolidated ?? 0) < 0 ? "negative" : undefined} />
                        {list.filter((a) => a.active).map((a) => (
                            <Kpi key={a.id} label={a.name} value={formatMoney(a.balance, a.currency)}
                                 caption={t(`enum.AccountType.${a.type}`)} tone={a.balance < 0 ? "negative" : undefined} />
                        ))}
                    </Kpis>
                    <div className="fms-toolbar">
                        <Typography.Text type="secondary">{t("accounts.hint")}</Typography.Text>
                        {control.editable && (
                            <Button type="primary" icon={<PlusOutlined />} onClick={() => setEditing({ mode: "create" })}>{t("account.create")}</Button>
                        )}
                    </div>
                    {accounts.error ? <Alert type="error" showIcon title={errorMessage(accounts.error)} /> : (
                        <Table<Account> rowKey="id" size="middle" columns={accountColumns} dataSource={list}
                                        loading={accounts.isPending} pagination={false} scroll={{ x: 800 }}
                                        rowClassName={(a) => (a.active ? "" : "fms-row-muted")}
                                        onRow={(item) => ({ onClick: () => setEditing({ mode: "edit", item }), style: { cursor: "pointer" } })}
                                        locale={{ emptyText: <Empty description={t("accounts.empty.text")} /> }} />
                    )}
                </>
            ),
        },
        {
            key: "transfers",
            label: t("accounts.tab.transfers"),
            children: (
                <>
                    <div className="fms-toolbar">
                        <PeriodPicker value={period} onChange={setPeriod} />
                        {treasury.editable && (
                            <Button type="primary" icon={<PlusOutlined />} onClick={() => setTransferOpen(true)}>{t("transfer.create")}</Button>
                        )}
                    </div>
                    {transfers.error ? <Alert type="error" showIcon title={errorMessage(transfers.error)} /> : (
                        <Table<Transfer> rowKey="id" size="middle" columns={transferColumns} dataSource={transfers.data ?? []}
                                         loading={transfers.isPending || transfers.isFetching} pagination={{ pageSize: 50, hideOnSinglePage: true }}
                                         scroll={{ x: 900 }} rowClassName={(x) => (x.status === "REVERSED" ? "fms-row-muted" : "")}
                                         locale={{ emptyText: <Empty description={t("transfers.empty")} /> }} />
                    )}
                </>
            ),
        },
    ];

    return (
        <div className="fms-panel">
            <ModuleReadOnlyNotice area={tab === "list" ? "TREASURY_CONTROL" : "TREASURY"} />
            <Tabs activeKey={tab} items={items}
                  onChange={(k) => void navigate({ to: "/accounts", search: { tab: k === "list" ? undefined : "transfers" } })} />
            <AccountDrawer open={editing.mode !== "closed"} account={editing.mode === "edit" ? editing.item : null}
                           defaultOpening={operations.data?.startDate ?? null} onClose={() => setEditing({ mode: "closed" })} />
            <TransferDrawer open={transferOpen} onClose={() => setTransferOpen(false)} />
            <ReasonModal open={reversing !== null} title={t("transfer.reverse.title")} text={t("transfer.reverse.text")}
                         okText={t("transfer.reverse")} onClose={() => setReversing(null)}
                         onSubmit={(reason) => reverse.mutateAsync({ id: reversing!.id, reason })} />
        </div>
    );
}
