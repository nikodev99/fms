import { useState } from "react";
import dayjs from "dayjs";
import { Alert, App, Button, DatePicker, Empty, Space, Table, Typography, type TableColumnsType } from "antd";
import { CalculatorOutlined, ReloadOutlined } from "@ant-design/icons";
import { usePayroll, usePreparePayroll, useRecomputePayroll } from "./api.ts";
import type { Payslip } from "./types";
import { PayslipDrawer } from "./PayslipDrawer";
import { PayslipStatusTag, monthLabel } from "./PayslipStatusTag";
import { Kpi, Kpis } from "@/components/finance/Kpi";
import { useModuleAccess } from "@/components/fleet/access";
import { errorMessage } from "@/lib/errors";
import { formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

/** Payslips of a month: prepare, recompute, then each payslip is reviewed, validated and paid. */
export function PayslipsTab() {
    const { message } = App.useApp();
    const prepareAccess = useModuleAccess("PAYROLL");
    const [period, setPeriod] = useState(dayjs().subtract(1, "month").format("YYYY-MM"));
    const payroll = usePayroll(period);
    const prepare = usePreparePayroll();
    const recompute = useRecomputePayroll();
    const [open, setOpen] = useState<Payslip | null>(null);
    const [error, setError] = useState<string | null>(null);
    const data = payroll.data;
    const currency = data?.currency ?? "XAF";
    const money = (v: number) => formatMoney(v, currency);
    const totals = data?.totals;
    const active = totals ? totals.drafts + totals.validated + totals.paid : 0;

    const run = async (action: () => Promise<unknown>, done: string) => {
        setError(null);
        try {
            await action();
            void message.success(done);
        } catch (e) {
            setError(errorMessage(e));
        }
    };

    const columns: TableColumnsType<Payslip> = [
        { title: t("payroll.driver"), dataIndex: "driverName", render: (v: string) => <Typography.Text strong>{v}</Typography.Text> },
        { title: t("payroll.scheme"), key: "scheme", render: (_, p) => t(`enum.PayScheme.${p.payScheme}`) },
        { title: t("payroll.base.short"), key: "base", align: "right", render: (_, p) => money(p.collectionsBase) },
        { title: t("payroll.gross"), key: "gross", align: "right", render: (_, p) => money(p.gross) },
        { title: t("payroll.deductions"), key: "deductions", align: "right",
            render: (_, p) => money(p.employeeContributions + p.its) },
        { title: t("payroll.recoveries"), key: "recoveries", align: "right",
            render: (_, p) => money(p.advanceRecovered + p.shortageRecovered + p.otherDebtRecovered) },
        { title: t("payroll.netPayable"), key: "net", align: "right",
            render: (_, p) => <Typography.Text strong>{money(p.netPayable)}</Typography.Text> },
        { title: t("payroll.employerCost.short"), key: "cost", align: "right", render: (_, p) => money(p.employerCost) },
        { title: t("payroll.status"), key: "status", render: (_, p) => <PayslipStatusTag status={p.status} /> },
    ];

    return (
        <>
            {totals && (
                <Kpis>
                    <Kpi label={t("payroll.kpi.gross")} value={money(totals.gross)} />
                    <Kpi label={t("payroll.kpi.net")} value={money(totals.netPayable)}
                         caption={t("payroll.kpi.net.caption", money(totals.recoveries))} />
                    <Kpi label={t("payroll.kpi.cost")} value={money(totals.employerCost)} caption={t("payroll.kpi.cost.caption")} />
                    <Kpi label={t("payroll.kpi.toPay")} value={money(totals.toPay)} tone={totals.toPay > 0 ? "warning" : undefined}
                         caption={t("payroll.kpi.progress.value", totals.paid, active)} />
                </Kpis>
            )}
            <div className="fms-toolbar">
                <Space wrap>
                    <DatePicker picker="month" allowClear={false} value={dayjs(`${period}-01`)} format="MMMM YYYY"
                                onChange={(d) => d && setPeriod(d.format("YYYY-MM"))} disabledDate={(d) => d.isAfter(dayjs(), "month")} />
                    <Typography.Text type="secondary">{t("payroll.count", data?.rows.length ?? 0)}</Typography.Text>
                </Space>
                {prepareAccess.editable && (
                    <Space wrap>
                        <Button icon={<ReloadOutlined />} disabled={!totals || totals.drafts === 0} loading={recompute.isPending}
                                onClick={() => void run(() => recompute.mutateAsync(period), t("payroll.recomputed", totals?.drafts ?? 0))}>
                            {t("payroll.recompute")}
                        </Button>
                        <Button type="primary" icon={<CalculatorOutlined />} disabled={!data?.preparable} loading={prepare.isPending}
                                onClick={() => void run(() => prepare.mutateAsync(period), t("payroll.preparedFor", monthLabel(period)))}>
                            {t("payroll.prepare")}
                        </Button>
                    </Space>
                )}
            </div>
            {error && <Alert type="error" showIcon closable={{ onClose: () => setError(null) }} style={{ marginBottom: 12 }} title={error} />}
            {data && !data.preparable && (
                <Alert type="info" showIcon style={{ marginBottom: 12 }}
                       title={data.firstMonth ? t("payroll.firstMonth", monthLabel(data.firstMonth)) : t("payroll.noStartDate")} />
            )}
            {payroll.error ? <Alert type="error" showIcon title={errorMessage(payroll.error)} /> : (
                <Table<Payslip> rowKey="id" size="middle" columns={columns} dataSource={data?.rows ?? []}
                                loading={payroll.isPending || payroll.isFetching} pagination={false} scroll={{ x: 1000 }}
                                rowClassName={(p) => (p.status === "CANCELLED" ? "fms-row-muted" : "")}
                                onRow={(p) => ({ onClick: () => setOpen(p), style: { cursor: "pointer" } })}
                                locale={{ emptyText: <Empty description={<>
                                        <Typography.Text strong>{t("payroll.empty.title")}</Typography.Text><br />{t("payroll.empty.text")}
                                    </>} /> }} />
            )}
            <PayslipDrawer payslip={open} onClose={() => setOpen(null)} />
        </>
    );
}
