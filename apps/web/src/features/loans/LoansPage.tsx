import { useState } from "react";
import { Alert, Button, Empty, Space, Table, Typography, type TableColumnsType } from "antd";
import { PlusOutlined } from "@ant-design/icons";
import { useLoans } from "./api.ts";
import type { Loan } from "./types";
import { LoanDrawer } from "./LoanDrawer";
import { LoanDetailDrawer } from "./LoanDetailDrawer";
import { LoanStatusTag } from "./LoanStatusTag";
import { Kpi, Kpis } from "@/components/finance/Kpi";
import { ModuleReadOnlyNotice, useModuleAccess } from "@/components/fleet/access";
import { errorMessage } from "@/lib/errors";
import { formatDate, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

type Editing = { open: false } | { open: true; loan: Loan | null };

/**
 * Finance › Loans: what is borrowed, the schedule, the instalments paid (principal = financing, interest and
 * insurance = financial charges, never operating expenses) and what is still owed.
 */
export function LoansPage() {
    const { editable } = useModuleAccess("LOANS");
    const loans = useLoans();
    const [editing, setEditing] = useState<Editing>({ open: false });
    const [shown, setShown] = useState<number | null>(null);
    const data = loans.data;
    const currency = data?.currency ?? "XAF";
    const money = (v: number) => formatMoney(v, currency);

    const columns: TableColumnsType<Loan> = [
        { title: t("loan.lender"), key: "lender", render: (_, l) => (
                <Space orientation="vertical" size={0}>
                    <Typography.Text strong>{l.label}</Typography.Text>
                    {l.purpose && <Typography.Text type="secondary" style={{ fontSize: 12 }}>{l.purpose}</Typography.Text>}
                </Space>
            ) },
        { title: t("loan.vehicles"), key: "vehicles", render: (_, l) => l.registrations.join(", ") || "—" },
        { title: t("loan.principal"), key: "principal", align: "right", render: (_, l) => money(l.principal) },
        { title: t("loan.annualRate"), key: "rate", align: "right", render: (_, l) => `${l.annualRate.toLocaleString("fr-FR")} %` },
        { title: t("loan.instalmentAmount"), key: "instalment", align: "right", render: (_, l) => money(l.instalmentTotal) },
        { title: t("loan.progress"), key: "progress", render: (_, l) => t("loan.progress.value", l.paidCount + l.settledCount, l.termCount) },
        { title: t("loan.outstanding"), key: "outstanding", align: "right",
            render: (_, l) => <Typography.Text strong>{money(l.outstanding)}</Typography.Text> },
        { title: t("loan.nextDue"), key: "next", render: (_, l) => l.status === "ACTIVE" && l.nextDue
                ? <Typography.Text type={l.nextDue.overdue ? "danger" : undefined}>{formatDate(l.nextDue.dueDate)} · {money(l.nextDue.total)}</Typography.Text>
                : "—" },
        { title: t("loan.status"), key: "status", render: (_, l) => <LoanStatusTag loan={l} /> },
    ];

    return (
        <div className="fms-panel">
            <ModuleReadOnlyNotice area="LOANS" />
            {data && (
                <Kpis>
                    <Kpi label={t("loans.kpi.outstanding")} value={money(data.outstanding)} caption={t("loans.kpi.active", data.active)} />
                    <Kpi label={t("loans.kpi.overdue")} value={money(data.overdueAmount)} tone={data.overdueCount > 0 ? "negative" : undefined}
                         caption={t("loans.kpi.overdue.caption", data.overdueCount)} />
                    <Kpi label={t("loans.kpi.dueSoon")} value={money(data.dueSoonAmount)} tone={data.dueSoonCount > 0 ? "warning" : undefined}
                         caption={t("loans.kpi.dueSoon.caption", data.dueSoonCount, data.alertDays)} />
                </Kpis>
            )}
            <div className="fms-toolbar">
                <Typography.Text type="secondary">{t("loans.count", data?.rows.length ?? 0)}</Typography.Text>
                {editable && (
                    <Button type="primary" icon={<PlusOutlined />} onClick={() => setEditing({ open: true, loan: null })}>{t("loan.create")}</Button>
                )}
            </div>
            {loans.error ? <Alert type="error" showIcon title={errorMessage(loans.error)} /> : (
                <Table<Loan> rowKey="id" size="middle" columns={columns} dataSource={data?.rows ?? []}
                             loading={loans.isPending || loans.isFetching} pagination={false} scroll={{ x: 1100 }}
                             rowClassName={(l) => (l.status === "CANCELLED" ? "fms-row-muted" : "")}
                             onRow={(l) => ({ onClick: () => setShown(l.id), style: { cursor: "pointer" } })}
                             locale={{ emptyText: <Empty description={t("loans.empty")} /> }} />
            )}
            <LoanDetailDrawer loanId={shown} onClose={() => setShown(null)}
                              onEdit={(loan) => setEditing({ open: true, loan })} />
            <LoanDrawer open={editing.open} loan={editing.open ? editing.loan : null} onClose={() => setEditing({ open: false })} />
        </div>
    );
}
