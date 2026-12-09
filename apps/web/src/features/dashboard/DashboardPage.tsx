import { useState, type ReactNode } from "react";
import dayjs from "dayjs";
import { Alert, Button, Card, DatePicker, Empty, Segmented, Space, Table, Tag, Typography, type TableColumnsType } from "antd";
import { ArrowRightOutlined, LeftOutlined, RightOutlined } from "@ant-design/icons";
import { Link } from "@tanstack/react-router";
import { useDashboard } from "./api.ts";
import type { Dashboard } from "./types";
import { MonthBars } from "@/components/charts/MonthBars";
import { Kpi, Kpis } from "@/components/finance/Kpi";
import { Amount } from "@/components/finance/Amount";
import { errorMessage } from "@/lib/errors";
import { formatDate, formatInteger, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

type VehicleRow = Dashboard["vehicles"][number];
type DriverRow = Dashboard["drivers"][number];

function rate(bp: number | null): string {
    return bp === null ? "—" : `${(bp / 100).toLocaleString("fr-FR", { maximumFractionDigits: 1 })} %`;
}

function Row({ label, value, strong }: { label: ReactNode; value: ReactNode; strong?: boolean }) {
    return (
        <div>
            <Typography.Text type={strong ? undefined : "secondary"} strong={strong}>{label}</Typography.Text>
            <Typography.Text strong={strong} className="fms-nowrap">{value}</Typography.Text>
        </div>
    );
}

/** Share of a category in its side, as a thin meter (the amount is printed next to it). */
function Breakdown({ rows, money }: { rows: Dashboard["revenueByCategory"]; money: (v: number) => string }) {
    if (rows.length === 0) return <Typography.Text type="secondary">{t("dashboard.none")}</Typography.Text>;
    const max = Math.max(...rows.map((r) => Math.abs(r.amount)), 1);
    return (
        <div className="fms-figure-list">
            {rows.slice(0, 8).map((r) => (
                <div key={r.categoryId} style={{ flexDirection: "column", gap: 4 }}>
                    <div style={{ display: "flex", justifyContent: "space-between", gap: 12 }}>
                        <Typography.Text>{r.name}</Typography.Text>
                        <Typography.Text className="fms-nowrap">{money(r.amount)}</Typography.Text>
                    </div>
                    <div className="fms-meter"><span style={{ width: `${(Math.abs(r.amount) / max) * 100}%` }} /></div>
                </div>
            ))}
        </div>
    );
}

/**
 * Dashboard (desktop DashboardScreen, enriched): what the fleet generated, what it cost, the operating result, the
 * cash really available next to what is owed, and who contributes — for a month or since the start date. Every figure
 * comes from the server.
 */
export function DashboardPage() {
    const [mode, setMode] = useState<"month" | "all">("month");
    const [month, setMonth] = useState(dayjs().format("YYYY-MM"));
    const dashboard = useDashboard(mode === "month" ? month : null);
    const d = dashboard.data;
    const money = (v: number) => formatMoney(v, d?.currency ?? "XAF");
    const shift = (n: number) => setMonth(dayjs(`${month}-01`).add(n, "month").format("YYYY-MM"));

    const toolbar = (
        <div className="fms-toolbar">
            <Space wrap>
                <Segmented value={mode} onChange={(v) => setMode(v as "month" | "all")}
                           options={[{ value: "month", label: t("dashboard.period.month") }, { value: "all", label: t("dashboard.period.all") }]} />
                {mode === "month" && (
                    <Space.Compact>
                        <Button icon={<LeftOutlined />} onClick={() => shift(-1)} aria-label={t("dashboard.previousMonth")} />
                        <DatePicker picker="month" allowClear={false} value={dayjs(`${month}-01`)} format="MMMM YYYY"
                                    onChange={(v) => v && setMonth(v.format("YYYY-MM"))} disabledDate={(v) => v.isAfter(dayjs(), "month")} />
                        <Button icon={<RightOutlined />} onClick={() => shift(1)} disabled={month >= dayjs().format("YYYY-MM")}
                                aria-label={t("dashboard.nextMonth")} />
                    </Space.Compact>
                )}
                {d && <Typography.Text type="secondary">{t("dashboard.range", formatDate(d.from), formatDate(d.to))}</Typography.Text>}
            </Space>
        </div>
    );

    if (dashboard.error) {
        return <div className="fms-panel">{toolbar}<Alert type="error" showIcon title={errorMessage(dashboard.error)} /></div>;
    }
    if (!d) {
        return <div className="fms-panel">{toolbar}<Card loading /></div>;
    }

    const c = d.collections;
    const r = d.result;
    const o = d.obligations;
    const labels = d.months.map((m) => dayjs(`${m.month}-01`).format("MMM YY"));

    const vehicleColumns: TableColumnsType<VehicleRow> = [
        { title: t("dashboard.vehicle"), key: "v", render: (_, v) => v.vehicleId === null
                ? <Typography.Text type="secondary">{t("dashboard.vehicle.unassigned")}</Typography.Text>
                : <Typography.Text strong>{v.registration}</Typography.Text> },
        { title: t("dashboard.revenue"), key: "r", align: "right", render: (_, v) => money(v.revenue) },
        { title: t("dashboard.expenses"), key: "e", align: "right", render: (_, v) => money(v.expenses) },
        { title: t("dashboard.contribution"), key: "c", align: "right",
            render: (_, v) => <Amount value={v.contribution} currency={d.currency} signed /> },
    ];

    const driverColumns: TableColumnsType<DriverRow> = [
        { title: t("dashboard.driver"), dataIndex: "name", render: (v: string) => <Typography.Text strong>{v}</Typography.Text> },
        { title: t("dashboard.expected"), key: "x", align: "right", render: (_, x) => money(x.expected) },
        { title: t("dashboard.received"), key: "r", align: "right", render: (_, x) => money(x.received) },
        { title: t("dashboard.missing"), key: "m", align: "right",
            render: (_, x) => (x.missing > 0 ? <Typography.Text type="danger">{money(x.missing)}</Typography.Text> : money(0)) },
        { title: t("dashboard.rate"), key: "t", align: "right", sorter: (a, b) => (a.rateBp ?? 99999) - (b.rateBp ?? 99999),
            render: (_, x) => (x.belowObjective ? <Tag color="red">{rate(x.rateBp)}</Tag> : rate(x.rateBp)) },
        { title: t("dashboard.debt"), key: "d", align: "right", sorter: (a, b) => a.debt - b.debt,
            render: (_, x) => (x.debt > 0 ? <Typography.Text type="warning">{money(x.debt)}</Typography.Text> : "—") },
    ];

    return (
        <div className="fms-panel">
            {toolbar}
            {!d.startDate && <Alert type="warning" showIcon style={{ marginBottom: 16 }} title={t("dashboard.noStartDate")} />}

            <Typography.Title level={5} className="fms-dashboard-section">{t("dashboard.section.today", formatDate(d.today))}</Typography.Title>
            <Kpis>
                <Kpi label={t("dashboard.today.received")} value={money(d.todayFigures.received)}
                     caption={t("dashboard.today.received.caption", money(d.todayFigures.expected), d.todayFigures.entries)} />
                <Kpi label={t("dashboard.today.points")} value={formatInteger(d.todayFigures.pendingPoints)}
                     tone={d.todayFigures.pendingPoints > 0 ? "warning" : undefined} caption={t("dashboard.today.points.caption")} />
                <Kpi label={t("dashboard.today.closings")} value={formatInteger(d.todayFigures.lateClosings)}
                     tone={d.todayFigures.lateClosings > 0 ? "warning" : undefined} caption={t("dashboard.today.closings.caption")} />
                <Kpi label={t("dashboard.kpi.vehicles")} value={`${d.fleet.inService} / ${d.fleet.vehicles}`}
                     caption={t("dashboard.kpi.vehicles.caption", d.fleet.broken, d.fleet.unavailable)} />
                <Kpi label={t("dashboard.kpi.drivers")} value={formatInteger(d.fleet.activeDrivers)}
                     caption={t("dashboard.kpi.drivers.caption", d.fleet.assignedDrivers)} />
            </Kpis>

            <Typography.Title level={5} className="fms-dashboard-section">{t("dashboard.section.period")}</Typography.Title>
            <Kpis>
                <Kpi label={t("dashboard.kpi.generated")} value={money(r.totalRevenue)}
                     caption={t("dashboard.kpi.generated.caption", money(c.received), money(c.expected))} tone="positive" />
                <Kpi label={t("dashboard.kpi.charges")} value={money(r.charges)}
                     caption={t("dashboard.kpi.charges.caption", money(r.payrollCost))} />
                <Kpi label={t("dashboard.kpi.result")} value={money(r.result)} tone={r.result < 0 ? "negative" : "positive"}
                     caption={t("dashboard.kpi.result.caption", rate(r.marginBp), money(r.financialCharges))} />
                <Kpi label={t("dashboard.kpi.cashFlow")} value={<Amount value={d.cashFlow.net} currency={d.currency} signed />}
                     caption={t("dashboard.kpi.cashFlow.caption")} />
                <Kpi label={t("dashboard.kpi.cash")} value={money(d.cash.consolidated)}
                     caption={t("dashboard.kpi.cash.caption", d.cash.accounts.filter((a) => a.active && a.included).length)} />
                <Kpi label={t("dashboard.kpi.rate")} value={rate(c.rateBp)}
                     tone={c.rateBp !== null && c.rateBp < c.objectiveBp ? "warning" : undefined}
                     caption={t("dashboard.kpi.rate.caption", rate(c.objectiveBp), money(c.missing), c.driversBelowObjective)} />
            </Kpis>

            <div className="fms-dashboard-grid">
                <Card size="small" title={t("dashboard.chart.collections")}>
                    <MonthBars title={t("dashboard.chart.collections")} labels={labels} format={money} series={[
                        { key: "expected", label: t("dashboard.series.expected"), color: "--fms-series-expected", values: d.months.map((m) => m.expected) },
                        { key: "received", label: t("dashboard.series.received"), color: "--fms-series-received", values: d.months.map((m) => m.received) },
                    ]} />
                </Card>
                <Card size="small" title={t("dashboard.chart.result")}>
                    <MonthBars title={t("dashboard.chart.result")} labels={labels} format={money} series={[
                        { key: "result", label: t("dashboard.series.result"), color: "--fms-series-positive",
                            negativeColor: "--fms-series-negative", values: d.months.map((m) => m.result) },
                    ]} />
                </Card>
                <Card size="small" title={t("dashboard.chart.cash")}>
                    <MonthBars title={t("dashboard.chart.cash")} labels={labels} format={money} series={[
                        { key: "in", label: t("dashboard.series.cashIn"), color: "--fms-series-in", values: d.months.map((m) => m.cashIn) },
                        { key: "out", label: t("dashboard.series.cashOut"), color: "--fms-series-out", values: d.months.map((m) => m.cashOut) },
                    ]} />
                </Card>
            </div>

            <div className="fms-dashboard-grid">
                <Card size="small" title={t("dashboard.card.result")}>
                    <div className="fms-figure-list">
                        <Row label={t("dashboard.result.revenue")} value={money(r.revenue)} />
                        <Row label={t("dashboard.result.shortageRecovered")} value={money(r.shortageRecovered)} />
                        <Row label={t("dashboard.result.expenses")} value={`− ${money(r.operatingExpenses)}`} />
                        <Row label={t("dashboard.result.payroll")} value={`− ${money(r.payrollCost)}`} />
                        <Row label={t("dashboard.result.total")} value={money(r.result)} strong />
                        <Typography.Text type="secondary" style={{ fontSize: 12 }}>{t("dashboard.result.note")}</Typography.Text>
                    </div>
                </Card>
                <Card size="small" title={t("dashboard.card.cashFlow")}>
                    <div className="fms-figure-list">
                        <Row label={t("dashboard.cash.opening", formatDate(d.from))} value={money(d.cash.openingConsolidated)} />
                        {d.cashFlow.natures.filter((n) => n.inflows !== 0 || n.outflows !== 0).map((n) => (
                            <Row key={n.nature} label={t(`enum.TransactionNature.${n.nature}`)}
                                 value={<Amount value={n.net} currency={d.currency} signed />} />
                        ))}
                        <Row label={t("dashboard.cash.closing", formatDate(d.to))} value={money(d.cash.closingConsolidated)} strong />
                        <Typography.Text type="secondary" style={{ fontSize: 12 }}>{t("dashboard.cash.note")}</Typography.Text>
                    </div>
                </Card>
                <Card size="small" title={t("dashboard.card.accounts")}
                      extra={<Link to="/accounts">{t("dashboard.open")} <ArrowRightOutlined /></Link>}>
                    <div className="fms-figure-list">
                        {d.cash.accounts.filter((a) => a.active).map((a) => (
                            <Row key={a.id} label={<>{a.name}{!a.included && <Tag style={{ marginLeft: 6 }}>{t("dashboard.cash.excluded")}</Tag>}</>}
                                 value={money(a.balance)} />
                        ))}
                        <Row label={t("dashboard.cash.consolidated")} value={money(d.cash.consolidated)} strong />
                    </div>
                </Card>
                <Card size="small" title={t("dashboard.card.obligations")}>
                    <div className="fms-figure-list">
                        <Typography.Text type="secondary" style={{ fontSize: 12 }}>{t("dashboard.obligations.owedToYou")}</Typography.Text>
                        <Row label={t("dashboard.obligations.shortages", o.driversInDebt)} value={money(o.driverShortages)} />
                        <Row label={t("dashboard.obligations.advances")} value={money(o.driverAdvances)} />
                        <Row label={t("dashboard.obligations.otherDebts")} value={money(o.driverOtherDebts)} />
                        <Typography.Text type="secondary" style={{ fontSize: 12 }}>{t("dashboard.obligations.youOwe")}</Typography.Text>
                        <Row label={t("dashboard.obligations.loans", o.activeLoans)} value={money(o.loanOutstanding)} />
                        {o.loanOverdueCount > 0 && (
                            <Row label={<Typography.Text type="danger">{t("dashboard.obligations.loanOverdue", o.loanOverdueCount)}</Typography.Text>}
                                 value={<Typography.Text type="danger">{money(o.loanOverdueAmount)}</Typography.Text>} />
                        )}
                        {o.loanNextDueDate && (
                            <Row label={t("dashboard.obligations.nextInstalment", formatDate(o.loanNextDueDate))} value={money(o.loanNextDueAmount ?? 0)} />
                        )}
                        <Row label={t("dashboard.obligations.interventions", o.unpaidInterventions)} value={money(o.unpaidInterventionsAmount)} />
                        {d.payroll && (
                            <Row label={t("dashboard.obligations.salaries", d.payroll.validatedUnpaid)} value={money(d.payroll.toPay)} />
                        )}
                        {d.payroll && d.payroll.drafts > 0 && (
                            <Typography.Text type="warning">{t("dashboard.obligations.drafts", d.payroll.drafts)}</Typography.Text>
                        )}
                    </div>
                </Card>
                <Card size="small" title={t("dashboard.card.revenue")}>
                    <Breakdown rows={d.revenueByCategory} money={money} />
                </Card>
                <Card size="small" title={t("dashboard.card.expenses")}>
                    <Breakdown rows={[...d.expensesByCategory, ...(r.payrollCost > 0
                        ? [{ categoryId: -1, name: t("dashboard.result.payroll"), amount: r.payrollCost }] : [])]
                        .sort((a, b) => b.amount - a.amount)} money={money} />
                </Card>
            </div>

            <div className="fms-dashboard-grid-wide">
                <Card size="small" title={t("dashboard.card.vehicles")}>
                    <Table<VehicleRow> rowKey={(v) => v.vehicleId ?? "none"} size="small" columns={vehicleColumns} dataSource={d.vehicles}
                                       pagination={d.vehicles.length > 10 ? { pageSize: 10 } : false} scroll={{ x: 460 }}
                                       locale={{ emptyText: <Empty description={t("dashboard.none")} /> }} />
                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>{t("dashboard.vehicles.note")}</Typography.Text>
                </Card>
                <Card size="small" title={t("dashboard.card.drivers")}>
                    <Table<DriverRow> rowKey="driverId" size="small" columns={driverColumns} dataSource={d.drivers}
                                      pagination={d.drivers.length > 10 ? { pageSize: 10 } : false} scroll={{ x: 560 }}
                                      locale={{ emptyText: <Empty description={t("dashboard.none")} /> }} />
                </Card>
            </div>

            <Card size="small" title={t("dashboard.transactions", d.transactionCount, formatDate(d.from), formatDate(d.to))}
                  extra={<Link to="/transactions">{t("dashboard.transactions.all")} <ArrowRightOutlined /></Link>}>
                <Table size="small" rowKey="id" pagination={false} dataSource={d.recent} scroll={{ x: 640 }}
                       locale={{ emptyText: <Empty description={t("dashboard.none")} /> }}
                       columns={[
                           { title: t("transaction.date"), dataIndex: "date", width: 110, render: (v: string) => formatDate(v) },
                           { title: t("transaction.category"), dataIndex: "categoryName" },
                           { title: t("transaction.label"), dataIndex: "label" },
                           { title: t("transaction.account"), dataIndex: "accountName" },
                           { title: t("transaction.amount"), key: "a", align: "right",
                               render: (_, x) => <Amount value={x.direction === "INFLOW" ? x.amount : -x.amount} currency={x.currency} signed
                                                         strike={x.reversedById !== null} /> },
                       ]} />
            </Card>
        </div>
    );
}
