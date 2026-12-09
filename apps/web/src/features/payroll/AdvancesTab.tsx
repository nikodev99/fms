import { useState } from "react";
import { Alert, Button, Empty, Space, Table, Tag, Typography, type TableColumnsType } from "antd";
import { MinusCircleOutlined, PlusOutlined } from "@ant-design/icons";
import { useAdvances } from "./api";
import { AdvanceDrawer } from "./AdvanceDrawer";
import type { Transaction } from "../treasury/types";
import { Amount } from "@/components/finance/Amount";
import { useModuleAccess } from "@/components/fleet/access";
import { errorMessage } from "@/lib/errors";
import { formatDate } from "@/lib/format";
import { t } from "@/i18n/t";

/**
 * Salary advances and their cash repayments. An advance is an outflow outside the result and a debt on the driver
 * account, recovered at payroll; a wrong one is reversed by the owner from the Transactions screen.
 */
export function AdvancesTab() {
    const treasury = useModuleAccess("TREASURY");
    const advances = useAdvances();
    const [mode, setMode] = useState<"grant" | "repay" | null>(null);
    const rows = advances.data ?? [];

    const columns: TableColumnsType<Transaction> = [
        { title: t("advance.date"), dataIndex: "date", width: 110, render: (v: string) => formatDate(v) },
        { title: t("advance.driver"), dataIndex: "driverName", render: (v: string | null) => <Typography.Text strong>{v}</Typography.Text> },
        { title: t("advance.kind"), key: "kind", render: (_, x) => {
                if (x.reversalOfId !== null) return <Tag color="purple">{t("transaction.state.reversal")}</Tag>;
                return x.direction === "OUTFLOW"
                    ? <Tag color="orange">{t("advance.kind.advance")}</Tag>
                    : <Tag color="green">{t("advance.kind.repayment")}</Tag>;
            } },
        { title: t("advance.label"), dataIndex: "label" },
        { title: t("advance.account"), dataIndex: "accountName" },
        { title: t("advance.amount"), key: "amount", align: "right", render: (_, x) => (
                <Amount value={x.direction === "INFLOW" ? x.amount : -x.amount} currency={x.currency} signed
                        strike={x.reversedById !== null} />
            ) },
        { title: t("collection.cashier"), dataIndex: "userName" },
    ];

    return (
        <>
            <div className="fms-toolbar">
                <Typography.Text type="secondary">{t("advance.intro")}</Typography.Text>
                {treasury.editable && (
                    <Space wrap>
                        <Button icon={<MinusCircleOutlined />} onClick={() => setMode("repay")}>{t("advance.repay")}</Button>
                        <Button type="primary" icon={<PlusOutlined />} onClick={() => setMode("grant")}>{t("advance.create")}</Button>
                    </Space>
                )}
            </div>
            {advances.error ? <Alert type="error" showIcon title={errorMessage(advances.error)} /> : (
                <Table<Transaction> rowKey="id" size="middle" columns={columns} dataSource={rows}
                                    loading={advances.isPending || advances.isFetching} pagination={{ pageSize: 50, hideOnSinglePage: true }}
                                    scroll={{ x: 900 }} rowClassName={(x) => (x.reversedById !== null || x.reversalOfId !== null ? "fms-row-muted" : "")}
                                    locale={{ emptyText: <Empty description={t("advance.empty")} /> }} />
            )}
            <AdvanceDrawer mode={mode} onClose={() => setMode(null)} />
        </>
    );
}
