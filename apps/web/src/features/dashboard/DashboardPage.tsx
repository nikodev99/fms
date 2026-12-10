import { lazy, Suspense, useState, type ReactNode } from "react";
import dayjs from "dayjs";
import { Alert, Button, Card, DatePicker, Empty, Skeleton, Space, Table, Tag, Typography, type TableColumnsType } from "antd";
import {
    ArrowRightOutlined,
    CloseCircleFilled,
    ExclamationCircleFilled, InfoCircleFilled,
    LeftOutlined,
    RightOutlined
} from "@ant-design/icons";
import {Link, useRouter} from "@tanstack/react-router";
import { useDashboard } from "./api";
import type { Breakdown, Dashboard, DashboardSection } from "./types";
import type { CategoryLine } from "./DashboardCharts";
import {alertDetail, alertTitle, useAlerts} from "../alerts/api";
import { Kpi, Kpis } from "@/components/finance/Kpi";
import { Amount } from "@/components/finance/Amount";
import { errorMessage } from "@/lib/errors";
import { formatDate, formatInteger, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";
import {type AppAlert, fixLocation} from "@/features/alerts/types.ts";

// The chart library comes with the dashboard only, after its figures.
const charts = () => import("./DashboardCharts");
const CollectionsChart = lazy(() => charts().then((m) => ({ default: m.CollectionsChart })));
const ResultChart = lazy(() => charts().then((m) => ({ default: m.ResultChart })));
const CashChart = lazy(() => charts().then((m) => ({ default: m.CashChart })));
const CategoryChart = lazy(() => charts().then((m) => ({ default: m.CategoryChart })));

type VehicleRow = NonNullable<Dashboard["vehicles"]>[number];
type DriverRow = NonNullable<Dashboard["drivers"]>[number];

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

function ChartSlot({ children }: { children: ReactNode }) {
    return <Suspense fallback={<Skeleton.Node active style={{ width: "100%", height: 240 }} />}>{children}</Suspense>;
}

function breakdownLabel(b: Breakdown): string {
    return b.kind === "PAYROLL" ? t("dashboard.result.payroll") : b.kind === "OTHERS" ? t("dashboard.others") : b.name ?? "";
}

function categoryLines(d: Dashboard): CategoryLine[] {
    const line = (side: CategoryLine["side"]) => (b: Breakdown, i: number): CategoryLine =>
        ({ key: `${side}-${b.kind}-${b.categoryId ?? i}`, label: breakdownLabel(b), side, amount: b.amount });
    return [...(d.revenueByCategory ?? []).map(line("revenue")), ...(d.expensesByCategory ?? []).map(line("expense"))];
}

const SEVERITY_ICONS: Record<AppAlert["severity"], ReactNode> = {
    CRITICAL: <CloseCircleFilled className="fms-alert-line-icon is-critical" />,
    WARNING: <ExclamationCircleFilled className="fms-alert-line-icon is-warning" />,
    INFO: <InfoCircleFilled className="fms-alert-line-icon is-info" />,
};

/**
 * Alerts next to the categories (or next to the vehicles for the fleet manager): one line each, the most serious first;
 * a click opens the module where it is fixed. The ways out (out of service…) stay in the alert centre.
 */
function AlertsCard() {
    const alerts = useAlerts();
    const router = useRouter();
    const list = alerts.data ?? [];
    return (
        <Card size="small" title={t("dashboard.card.alerts", list.length)} className="fms-dashboard-alerts">
            {alerts.isPending ? <Skeleton active /> : list.length === 0
                ? <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={t("alert.none")} />
                : <ul className="fms-alert-lines">
                    {list.map((a) => (
                        <li key={a.key}>
                            <button type="button" className="fms-alert-line" disabled={!a.canFix}
                                    title={`${t(`alert.severity.${a.severity}`)} · ${alertDetail(a)}`}
                                    onClick={() => router.history.push(fixLocation(a).href)}>
                                {SEVERITY_ICONS[a.severity]}
                                <span className="fms-alert-line-title">{alertTitle(a)}</span>
                                <span className="fms-alert-line-detail">{alertDetail(a)}</span>
                            </button>
                        </li>
                    ))}
                </ul>}
        </Card>
    );
}

/**
 * Dashboard of a month (desktop DashboardScreen, enriched): what the fleet generated, what it cost, the operating
 * result, the cash really available next to what is owed, and who contributes. The server sends only the sections of
 * the member's role (owner and accountant: everything; cashier: the desk, the collections, the accounts; fleet
 * manager: the fleet, the alerts, the vehicles). Every figure comes from the server.
 */
export function DashboardPage() {
    const current = dayjs().format("YYYY-MM");
    const [month, setMonth] = useState(current);
    const dashboard = useDashboard(month);
    const d = dashboard.data;
    const money = (v: number) => formatMoney(v, d?.currency ?? "XAF");
    const shift = (n: number) => setMonth(dayjs(`${month}-01`).add(n, "month").format("YYYY-MM"));

    const toolbar = (
        <div className="fms-toolbar">
            <Space wrap>
                <Space.Compact>
                    <Button icon={<LeftOutlined />} onClick={() => shift(-1)} aria-label={t("dashboard.previousMonth")} />
                    <DatePicker picker="month" allowClear={false} value={dayjs(`${month}-01`)} format="MMMM YYYY"
                                onChange={(v) => v && setMonth(v.format("YYYY-MM"))} disabledDate={(v) => v.isAfter(dayjs(), "month")} />
                    <Button icon={<RightOutlined />} onClick={() => shift(1)} disabled={month >= current}
                            aria-label={t("dashboard.nextMonth")} />
                </Space.Compact>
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

    const has = (s: DashboardSection) => d.sections.includes(s);
    const labels = (months: { month: string }[]) => months.map((m) => dayjs(`${m.month}-01`).format("MMM YY"));
    const c = d.collections;
    const r = d.result;
    const o = d.obligations;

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

    const todayKpis = d.todayFigures && (
        <>
            <Kpi label={t("dashboard.today.received")} value={money(d.todayFigures.received)}
                 caption={t("dashboard.today.received.caption", money(d.todayFigures.expected), d.todayFigures.entries)} />
            <Kpi label={t("dashboard.today.points")} value={formatInteger(d.todayFigures.pendingPoints)}
                 tone={d.todayFigures.pendingPoints > 0 ? "warning" : undefined} caption={t("dashboard.today.points.caption")} />
            <Kpi label={t("dashboard.today.closings")} value={formatInteger(d.todayFigures.lateClosings)}
                 tone={d.todayFigures.lateClosings > 0 ? "warning" : undefined} caption={t("dashboard.today.closings.caption")} />
        </>
    );
    const fleetKpis = d.fleet && (
        <>
            <Kpi label={t("dashboard.kpi.vehicles")} value={`${d.fleet.inService} / ${d.fleet.vehicles}`}
                 caption={t("dashboard.kpi.vehicles.caption", d.fleet.broken, d.fleet.unavailable)} />
            <Kpi label={t("dashboard.kpi.drivers")} value={formatInteger(d.fleet.activeDrivers)}
                 caption={t("dashboard.kpi.drivers.caption", d.fleet.assignedDrivers)} />
        </>
    );

    const accountsCard = d.cash && (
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
    );

    const vehiclesCard = d.vehicles && (
        <Card size="small" title={t("dashboard.card.vehicles")}>
            <Table<VehicleRow> rowKey={(v) => v.vehicleId ?? "none"} size="small" columns={vehicleColumns} dataSource={d.vehicles}
                               pagination={d.vehicles.length > 10 ? { pageSize: 10 } : false} scroll={{ x: 460 }}
                               locale={{ emptyText: <Empty description={t("dashboard.none")} /> }} />
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>{t("dashboard.vehicles.note")}</Typography.Text>
        </Card>
    );

    const driversCard = d.drivers && (
        <Card size="small" title={t("dashboard.card.drivers")}>
            <Table<DriverRow> rowKey="driverId" size="small" columns={driverColumns} dataSource={d.drivers}
                              pagination={d.drivers.length > 10 ? { pageSize: 10 } : false} scroll={{ x: 560 }}
                              locale={{ emptyText: <Empty description={t("dashboard.none")} /> }} />
        </Card>
    );

    return (
        <div className="fms-panel">
            {toolbar}
            {!d.startDate && <Alert type="warning" showIcon style={{ marginBottom: 16 }} title={t("dashboard.noStartDate")} />}

            {(todayKpis || fleetKpis) && (
                <>
                    <Typography.Title level={5} className="fms-dashboard-section">
                        {t("dashboard.section.today", formatDate(d.today))}
                    </Typography.Title>
                    <Kpis>{todayKpis}{fleetKpis}</Kpis>
                </>
            )}

            {(c || r || d.cash) && (
                <>
                    <Typography.Title level={5} className="fms-dashboard-section">{t("dashboard.section.period")}</Typography.Title>
                    <Kpis>
                        {r && c && (
                            <Kpi label={t("dashboard.kpi.generated")} value={money(r.totalRevenue)}
                                 caption={t("dashboard.kpi.generated.caption", money(c.received), money(c.expected))} tone="positive" />
                        )}
                        {r && <Kpi label={t("dashboard.kpi.charges")} value={money(r.charges)}
                                   caption={t("dashboard.kpi.charges.caption", money(r.payrollCost))} />}
                        {r && <Kpi label={t("dashboard.kpi.result")} value={money(r.result)} tone={r.result < 0 ? "negative" : "positive"}
                                   caption={t("dashboard.kpi.result.caption", rate(r.marginBp), money(r.financialCharges))} />}
                        {d.cashFlow && <Kpi label={t("dashboard.kpi.cashFlow")} value={<Amount value={d.cashFlow.net} currency={d.currency} signed />}
                                            caption={t("dashboard.kpi.cashFlow.caption")} />}
                        {c && !r && <Kpi label={t("dashboard.kpi.collected")} value={money(c.received)}
                                         caption={t("dashboard.kpi.collected.caption", money(c.expected), c.entries)} />}
                        {d.cash && <Kpi label={t("dashboard.kpi.cash")} value={money(d.cash.consolidated)}
                                        caption={t("dashboard.kpi.cash.caption", d.cash.accounts.filter((a) => a.active && a.included).length)} />}
                        {c && <Kpi label={t("dashboard.kpi.rate")} value={rate(c.rateBp)}
                                   tone={c.rateBp !== null && c.rateBp < c.objectiveBp ? "warning" : undefined}
                                   caption={t("dashboard.kpi.rate.caption", rate(c.objectiveBp), money(c.missing), c.driversBelowObjective)} />}
                    </Kpis>
                </>
            )}

            {(d.collectionMonths || d.financeMonths) && (
                <div className="fms-dashboard-grid">
                    {d.collectionMonths && (
                        <Card size="small" title={t("dashboard.chart.collections")}>
                            <ChartSlot>
                                <CollectionsChart labels={labels(d.collectionMonths)} format={money}
                                                  expected={d.collectionMonths.map((m) => m.expected)} received={d.collectionMonths.map((m) => m.received)} />
                            </ChartSlot>
                        </Card>
                    )}
                    {d.financeMonths && (
                        <Card size="small" title={t("dashboard.chart.result")}>
                            <ChartSlot>
                                <ResultChart labels={labels(d.financeMonths)} format={money} values={d.financeMonths.map((m) => m.result)} />
                            </ChartSlot>
                        </Card>
                    )}
                    {d.financeMonths && (
                        <Card size="small" title={t("dashboard.chart.cash")}>
                            <ChartSlot>
                                <CashChart labels={labels(d.financeMonths)} format={money}
                                           cashIn={d.financeMonths.map((m) => m.cashIn)} cashOut={d.financeMonths.map((m) => m.cashOut)} />
                            </ChartSlot>
                        </Card>
                    )}
                </div>
            )}

            {r && d.cashFlow && o && (
                <div className="fms-dashboard-grid-4">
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
                            {d.cash && <Row label={t("dashboard.cash.opening", formatDate(d.from))} value={money(d.cash.openingConsolidated)} />}
                            {d.cashFlow.natures.filter((n) => n.inflows !== 0 || n.outflows !== 0).map((n) => (
                                <Row key={n.nature} label={t(`enum.TransactionNature.${n.nature}`)}
                                     value={<Amount value={n.net} currency={d.currency} signed />} />
                            ))}
                            {d.cash && <Row label={t("dashboard.cash.closing", formatDate(d.to))} value={money(d.cash.closingConsolidated)} strong />}
                            <Typography.Text type="secondary" style={{ fontSize: 12 }}>{t("dashboard.cash.note")}</Typography.Text>
                        </div>
                    </Card>
                    {accountsCard}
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
                </div>
            )}

            {d.revenueByCategory ? (
                <div className="fms-dashboard-grid-wide">
                    <Card size="small" title={t("dashboard.card.categories")}>
                        <ChartSlot><CategoryChart lines={categoryLines(d)} format={money} /></ChartSlot>
                    </Card>
                    {has("ALERTS") && <AlertsCard />}
                </div>
            ) : has("ALERTS") && (
                <div className="fms-dashboard-grid-wide">{vehiclesCard}<AlertsCard /></div>
            )}

            {r ? (vehiclesCard || driversCard) && (
                <div className="fms-dashboard-grid-tables">{vehiclesCard}{driversCard}</div>
            ) : (accountsCard || driversCard) && (
                <div className="fms-dashboard-grid-tables">{accountsCard}{driversCard}</div>
            )}

            {!r && !has("ALERTS") && vehiclesCard}

            {d.recent && (
                <Card size="small" title={t("dashboard.transactions", d.transactionCount ?? 0, formatDate(d.from), formatDate(d.to))}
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
            )}
        </div>
    );
}
