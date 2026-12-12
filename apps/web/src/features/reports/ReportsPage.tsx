import { lazy, Suspense, useState, type ReactNode } from "react";
import dayjs from "dayjs";
import { Alert, DatePicker, Progress, Segmented, Skeleton, Space, Table, Tabs, Tag, Typography, type TableColumnsType } from "antd";
import { getRouteApi } from "@tanstack/react-router";
import { useComparisonReport, useDriversReport, useForecastReport, useVehiclesReport } from "./api";
import { REPORT_TABS, type CategoryCompare, type DriverRow, type ForecastPeriod, type MonthFigures, type ReportTab,
    type VehicleRow } from "./types";
import { Kpi, Kpis } from "@/components/finance/Kpi";
import { PlanLock, useFeature } from "../settings/access";
import type { SettingsFeature } from "../settings/api";
import { errorMessage } from "@/lib/errors";
import { API_DATE_FORMAT, DATE_FORMAT, formatBp, formatChangeBp, formatDate, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

/** Amount cells on one line (the header may still wrap). */
const nowrap = () => ({ className: "fms-nowrap" });


const FEATURE: Record<ReportTab, SettingsFeature> = {
    vehicles: "vehicle_profitability",
    drivers: "driver_comparison",
    comparison: "period_comparison",
    forecast: "cash_forecast",
};

const route = getRouteApi("/app/reports");

// the chart library is loaded with the charts only (separate chunk, as on the dashboard)
const charts = () => import("./ReportCharts");
const VehicleProfitChart = lazy(() => charts().then((m) => ({ default: m.VehicleProfitChart })));
const YearCompareChart = lazy(() => charts().then((m) => ({ default: m.YearCompareChart })));

function ChartSlot({ children }: { children: ReactNode }) {
    return <Suspense fallback={<Skeleton.Node active style={{ width: "100%", height: 240 }} />}>{children}</Suspense>;
}

/** Analysis › Reports (Standard, ADR SaaS-009): owner and accountant. Each tab has its own feature. */
export function ReportsPage() {
    const search = route.useSearch();
    const navigate = route.useNavigate();
    const tab: ReportTab = search.tab ?? "vehicles";
    const items = REPORT_TABS.map((key) => ({
        key,
        label: <Space size={6}>{t(`report.tab.${key}`)}<PlanLock feature={FEATURE[key]} /></Space>,
        children: <Gate feature={FEATURE[key]} tab={key} />,
    }));
    return (
        <div className="fms-panel">
            <Tabs activeKey={tab} items={items} destroyOnHidden
                  onChange={(k) => void navigate({ to: "/reports", search: { tab: k === "vehicles" ? undefined : (k as ReportTab) } })} />
        </div>
    );
}

/** The report, or what it shows and the plan that unlocks it. */
function Gate({ feature, tab }: { feature: SettingsFeature; tab: ReportTab }) {
    const access = useFeature(feature);
    if (access.loading) {
        return null;
    }
    if (!access.entitled) {
        return (
            <Alert type="info" showIcon title={<Space>{t(`report.${tab}.title`)}<PlanLock feature={feature} /></Space>}
                   description={t(`report.${tab}.locked`)} />
        );
    }
    switch (tab) {
        case "vehicles":
            return <VehiclesTab />;
        case "drivers":
            return <DriversTab />;
        case "comparison":
            return <ComparisonTab />;
        case "forecast":
            return <ForecastTab />;
    }
}

function Intro({ children }: { children: ReactNode }) {
    return <Typography.Paragraph type="secondary" style={{ marginBottom: 12 }}>{children}</Typography.Paragraph>;
}

// ---------------------------------------------------------------------------------------------- vehicles

function VehiclesTab() {
    const [range, setRange] = useState<[string, string]>([dayjs().startOf("year").format("YYYY-MM"), dayjs().format("YYYY-MM")]);
    const report = useVehiclesReport(range[0], range[1], true);
    const data = report.data;
    const currency = data?.currency ?? "XAF";
    const money = (v: number) => formatMoney(v, currency);
    const best = data?.vehicles[0];
    const worst = data && data.vehicles.length > 1 ? data.vehicles[data.vehicles.length - 1] : undefined;

    const columns: TableColumnsType<VehicleRow> = [
        { title: t("report.vehicle"), dataIndex: "registration", fixed: "left",
            render: (v: string) => <Typography.Text strong>{v}</Typography.Text> },
        { title: t("report.revenue"), key: "revenue", align: "right", onCell: nowrap, render: (_, r) => money(r.revenue) },
        { title: t("report.operatingCosts"), key: "costs", align: "right", onCell: nowrap, render: (_, r) => money(r.operatingCosts) },
        { title: t("report.repairs"), key: "repairs", align: "right", onCell: nowrap, render: (_, r) => money(r.repairs) },
        { title: t("report.salaries"), key: "salaries", align: "right", onCell: nowrap, render: (_, r) => money(r.salaries) },
        { title: t("report.financialCharges"), key: "fin", align: "right", onCell: nowrap, render: (_, r) => money(r.financialCharges) },
        { title: t("report.profit"), key: "profit", align: "right", onCell: nowrap, render: (_, r) => (
                <Typography.Text strong type={r.profit < 0 ? "danger" : "success"}>{money(r.profit)}</Typography.Text>
            ) },
        { title: t("report.margin"), key: "margin", align: "right", onCell: nowrap, render: (_, r) => formatBp(r.marginBp) },
        { title: t("report.principal"), key: "principal", align: "right", onCell: nowrap, render: (_, r) => money(r.principalRepaid) },
        { title: t("report.cash"), key: "cash", align: "right", onCell: nowrap, render: (_, r) => (
                <Typography.Text type={r.cash < 0 ? "danger" : undefined}>{money(r.cash)}</Typography.Text>
            ) },
        { title: t("report.payback"), key: "payback", align: "right", onCell: nowrap, render: (_, r) => (r.paybackBp === null ? "—" : (
                <Space size={6}>
                    <Progress percent={Math.max(0, Math.min(100, r.paybackBp / 100))} size="small" showInfo={false} style={{ width: 60 }} />
                    {formatBp(r.paybackBp, 0)}
                </Space>
            )) },
    ];

    return (
        <>
            <Intro>{t("report.vehicles.intro")}</Intro>
            <div className="fms-toolbar">
                <DatePicker.RangePicker picker="month" allowClear={false} format="MMM YYYY"
                                        value={[dayjs(`${range[0]}-01`), dayjs(`${range[1]}-01`)]} disabledDate={(d) => d.isAfter(dayjs(), "month")}
                                        onChange={(v) => v?.[0] && v[1] && setRange([v[0].format("YYYY-MM"), v[1].format("YYYY-MM")])} />
            </div>
            {report.error && <Alert type="error" showIcon title={errorMessage(report.error)} />}
            {data && (
                <Kpis>
                    <Kpi label={t("report.revenue")} value={money(data.revenue)} caption={t("report.vehicles.count", data.vehicles.length)} />
                    <Kpi label={t("report.profit")} value={money(data.profit)} tone={data.profit < 0 ? "negative" : "positive"}
                         caption={t("report.profit.caption")} />
                    <Kpi label={t("report.best")} value={best ? best.registration : "—"} caption={best ? money(best.profit) : undefined} />
                    <Kpi label={t("report.worst")} value={worst ? worst.registration : "—"}
                         tone={worst && worst.profit < 0 ? "negative" : undefined} caption={worst ? money(worst.profit) : undefined} />
                </Kpis>
            )}
            <Table<VehicleRow> rowKey="vehicleId" size="middle" columns={columns} dataSource={data?.vehicles ?? []}
                               loading={report.isPending || report.isFetching} pagination={false} scroll={{ x: 1300 }} />
            {data && data.vehicles.length > 0 && (
                <div style={{ marginTop: 16 }}>
                    <Typography.Title level={5}>{t("report.profitByVehicle")}</Typography.Title>
                    <ChartSlot><VehicleProfitChart vehicles={data.vehicles} format={money} /></ChartSlot>
                </div>
            )}
            <Typography.Paragraph type="secondary" style={{ marginTop: 12 }}>{t("report.vehicles.method")}</Typography.Paragraph>
        </>
    );
}

// ---------------------------------------------------------------------------------------------- drivers

function DriversTab() {
    const [range, setRange] = useState<[string, string]>([
        dayjs().startOf("month").format(API_DATE_FORMAT), dayjs().endOf("month").format(API_DATE_FORMAT)]);
    const report = useDriversReport(range[0], range[1], true);
    const data = report.data;
    const currency = data?.currency ?? "XAF";
    const money = (v: number) => formatMoney(v, currency);
    const rate = (received: number, expected: number) => (expected > 0 ? Math.round((received * 10_000) / expected) : null);

    const columns: TableColumnsType<DriverRow> = [
        { title: "#", dataIndex: "rank", width: 48 },
        { title: t("report.driver"), dataIndex: "name", render: (v: string) => <Typography.Text strong>{v}</Typography.Text> },
        { title: t("report.expected"), key: "expected", align: "right", onCell: nowrap, render: (_, r) => money(r.expected) },
        { title: t("report.received"), key: "received", align: "right", onCell: nowrap, render: (_, r) => money(r.received) },
        { title: t("report.rate"), key: "rate", align: "right", onCell: nowrap, render: (_, r) => formatBp(r.rateBp) },
        { title: t("report.regularity"), key: "regularity", onCell: nowrap, render: (_, r) => (r.regularityBp === null ? "—" : (
                <Space size={6}>
                    <Progress percent={r.regularityBp / 100} size="small" showInfo={false} style={{ width: 70 }}
                              status={r.regularityBp < 7000 ? "exception" : "normal"} />
                    {formatBp(r.regularityBp, 0)}
                </Space>
            )) },
        { title: t("report.days"), key: "days", render: (_, r) => (
                <Space size={4}>
                    <Tag color="green">{r.fullDays}</Tag><Tag color="orange">{r.partialDays}</Tag><Tag color="red">{r.missedDays}</Tag>
                    {r.exemptDays > 0 && <Tag>{r.exemptDays}</Tag>}
                </Space>
            ) },
        ...(data?.projected ? [
            { title: t("report.projectedReceived"), key: "projReceived", align: "right" as const,
                render: (_: unknown, r: DriverRow) => money(r.projectedReceived) },
            { title: t("report.projectedRate"), key: "projRate", align: "right" as const,
                render: (_: unknown, r: DriverRow) => formatBp(rate(r.projectedReceived, r.projectedExpected)) },
        ] : []),
    ];

    return (
        <>
            <Intro>{t("report.drivers.intro")}</Intro>
            <div className="fms-toolbar">
                <DatePicker.RangePicker allowClear={false} format={DATE_FORMAT} value={[dayjs(range[0]), dayjs(range[1])]}
                                        presets={[
                                            { label: t("period.thisMonth"), value: [dayjs().startOf("month"), dayjs().endOf("month")] },
                                            { label: t("period.lastMonth"), value: [dayjs().subtract(1, "month").startOf("month"), dayjs().subtract(1, "month").endOf("month")] },
                                            { label: t("report.period.quarter"), value: [dayjs().subtract(2, "month").startOf("month"), dayjs().endOf("month")] },
                                            { label: t("report.period.year"), value: [dayjs().startOf("year"), dayjs().endOf("year")] },
                                        ]}
                                        onChange={(v) => v?.[0] && v[1] && setRange([v[0].format(API_DATE_FORMAT), v[1].format(API_DATE_FORMAT)])} />
                {data?.projected && <Tag color="blue">{t("report.drivers.projectedTag", formatDate(data.to))}</Tag>}
            </div>
            {report.error && <Alert type="error" showIcon title={errorMessage(report.error)} />}
            {data && (
                <Kpis>
                    <Kpi label={t("report.received")} value={money(data.received)} caption={t("report.drivers.of", money(data.expected))} />
                    <Kpi label={t("report.rate")} value={formatBp(rate(data.received, data.expected))}
                         tone={(rate(data.received, data.expected) ?? 10_000) < 9000 ? "warning" : undefined} />
                    {data.projected && (
                        <Kpi label={t("report.projectedReceived")} value={money(data.projectedReceived)}
                             caption={t("report.drivers.of", money(data.projectedExpected))} />
                    )}
                    {data.projected && (
                        <Kpi label={t("report.projectedGap")} value={money(data.projectedExpected - data.projectedReceived)}
                             tone={data.projectedExpected - data.projectedReceived > 0 ? "warning" : undefined}
                             caption={t("report.projectedGap.caption")} />
                    )}
                </Kpis>
            )}
            <Table<DriverRow> rowKey="driverId" size="middle" columns={columns} dataSource={data?.drivers ?? []}
                              loading={report.isPending || report.isFetching} pagination={false} scroll={{ x: 1000 }} />
            <Typography.Paragraph type="secondary" style={{ marginTop: 12 }}>{t("report.drivers.method")}</Typography.Paragraph>
        </>
    );
}

// ---------------------------------------------------------------------------------------------- comparison

type Measure = "revenue" | "charges" | "result" | "collections";
const MEASURES: Measure[] = ["revenue", "charges", "result", "collections"];

function ComparisonTab() {
    const [month, setMonth] = useState(dayjs().format("YYYY-MM"));
    const [measure, setMeasure] = useState<Measure>("revenue");
    const report = useComparisonReport(month, true);
    const data = report.data;
    const currency = data?.currency ?? "XAF";
    const money = (v: number) => formatMoney(v, currency);
    const year = Number(month.slice(0, 4));
    const monthsOf = (y: number) => (data?.series ?? []).filter((f) => f.month.startsWith(`${y}-`));
    const current = monthsOf(year);
    const previous = monthsOf(year - 1).slice(0, current.length);
    const labels = current.map((f) => dayjs(`${f.month}-01`).format("MMM"));
    const tone = (m: Measure, bp: number | null) => (bp === null || bp === 0 ? undefined
        : (m === "charges" ? bp < 0 : bp > 0) ? "positive" : "negative");

    const compareKpis = (title: string, now: MonthFigures, before: MonthFigures, changes: Record<Measure, number | null>) => (
        <>
            <Typography.Title level={5} style={{ marginTop: 0 }}>{title}</Typography.Title>
            <Kpis>
                {MEASURES.map((m) => (
                    <Kpi key={m} label={t(`report.measure.${m}`)} value={money(now[m])} tone={tone(m, changes[m])}
                         caption={t("report.compare.caption", formatChangeBp(changes[m]), money(before[m]))} />
                ))}
            </Kpis>
        </>
    );

    const columns: TableColumnsType<CategoryCompare> = [
        { title: t("report.category"), dataIndex: "name" },
        { title: t("report.side"), key: "side", render: (_, c) => t(`enum.TransactionDirection.${c.direction}`) },
        { title: data ? dayjs(`${data.month}-01`).format("MMMM YYYY") : "", key: "current", align: "right", onCell: nowrap, render: (_, c) => money(c.current) },
        { title: data ? dayjs(`${data.previousMonth}-01`).format("MMMM YYYY") : "", key: "previous", align: "right", onCell: nowrap, render: (_, c) => money(c.previous) },
        { title: t("report.change"), key: "change", align: "right", onCell: nowrap, render: (_, c) => formatChangeBp(c.changeBp) },
    ];

    return (
        <>
            <Intro>{t("report.comparison.intro")}</Intro>
            <div className="fms-toolbar">
                <DatePicker picker="month" allowClear={false} value={dayjs(`${month}-01`)} format="MMMM YYYY"
                            onChange={(d) => d && setMonth(d.format("YYYY-MM"))} disabledDate={(d) => d.isAfter(dayjs(), "month")} />
            </div>
            {report.error && <Alert type="error" showIcon title={errorMessage(report.error)} />}
            {data && (
                <>
                    {compareKpis(t("report.compare.month", dayjs(`${data.month}-01`).format("MMMM YYYY"), dayjs(`${data.previousMonth}-01`).format("MMMM YYYY")),
                        data.current, data.previous, data.changes)}
                    {compareKpis(t("report.compare.ytd", year, year - 1), data.yearToDate, data.previousYearToDate, data.yearToDateChanges)}
                    <div className="fms-chart-head" style={{ margin: "8px 0" }}>
                        <Typography.Title level={5} style={{ margin: 0 }}>{t("report.compare.byMonth")}</Typography.Title>
                        <Segmented size="small" value={measure} onChange={(v) => setMeasure(v as Measure)}
                                   options={MEASURES.map((m) => ({ value: m, label: t(`report.measure.${m}`) }))} />
                    </div>
                    <ChartSlot><YearCompareChart labels={labels} previous={previous.map((f) => f[measure])} current={current.map((f) => f[measure])}
                                                 previousLabel={String(year - 1)} currentLabel={String(year)} format={money} /></ChartSlot>
                    <Typography.Title level={5}>{t("report.compare.categories")}</Typography.Title>
                    <Table<CategoryCompare> rowKey={(c) => `${c.direction}-${c.categoryId}`} size="small" columns={columns}
                                            dataSource={data.categories} pagination={false} scroll={{ x: 640 }} />
                </>
            )}
        </>
    );
}

// ---------------------------------------------------------------------------------------------- forecast

function ForecastTab() {
    const report = useForecastReport(true);
    const data = report.data;
    const currency = data?.currency ?? "XAF";
    const money = (v: number) => formatMoney(v, currency);
    if (report.error) {
        return <Alert type="error" showIcon title={errorMessage(report.error)} />;
    }
    if (!data) {
        return null;
    }
    const f = data.forecast;
    const nextLabel = dayjs(`${f.next.month}-01`).format("MMMM YYYY");
    const verdictType = f.verdict === "ENOUGH" ? "success" : f.verdict === "TIGHT" ? "warning" : "error";

    const periodTable = (title: string, p: ForecastPeriod) => (
        <div>
            <Typography.Title level={5}>{title}</Typography.Title>
            <Table size="small" pagination={false} rowKey="key" showHeader={false}
                   dataSource={[
                       { key: "opening", label: t("forecast.opening"), amount: p.opening, strong: true },
                       ...p.lines.map((l) => ({ key: l.key, label: t(l.key), amount: l.amount, strong: false })),
                       { key: "closing", label: t("forecast.closing"), amount: p.closing, strong: true },
                   ]}
                   columns={[
                       { dataIndex: "label", render: (v: string, r: { strong: boolean }) => (r.strong ? <Typography.Text strong>{v}</Typography.Text> : v) },
                       { dataIndex: "amount", align: "right", onCell: nowrap, render: (v: number, r: { strong: boolean; key: string }) => (
                               <Typography.Text strong={r.strong} type={v < 0 && r.strong ? "danger" : undefined}>
                                   {r.strong ? money(v) : `${v > 0 ? "+" : v < 0 ? "−" : ""}${money(Math.abs(v))}`}
                               </Typography.Text>
                           ) },
                   ]} />
        </div>
    );

    return (
        <>
            <Intro>{t("forecast.intro")}</Intro>
            <Alert type={verdictType} showIcon style={{ marginBottom: 16 }} title={t(`forecast.verdict.${f.verdict}`, nextLabel)}
                   description={t(`forecast.verdict.${f.verdict}.text`, money(f.next.closing), money(f.next.outflows))} />
            <Kpis>
                <Kpi label={t("forecast.today")} value={money(f.today)} caption={formatDate(data.today)} />
                <Kpi label={t("forecast.endOfMonth")} value={money(f.current.closing)} tone={f.current.closing < 0 ? "negative" : undefined}
                     caption={dayjs(`${f.current.month}-01`).format("MMMM YYYY")} />
                <Kpi label={t("forecast.endOfNext")} value={money(f.next.closing)}
                     tone={f.next.closing < 0 ? "negative" : f.verdict === "TIGHT" ? "warning" : "positive"} caption={nextLabel} />
                {data.reserved !== null && (
                    <Kpi label={t("forecast.reserved")} value={money(data.reserved)} caption={t("forecast.reserved.caption")} />
                )}
            </Kpis>
            <div className="fms-dashboard-grid">
                {periodTable(t("forecast.rest", dayjs(`${f.current.month}-01`).format("MMMM YYYY")), f.current)}
                {periodTable(t("forecast.next", nextLabel), f.next)}
            </div>
            <Typography.Paragraph type="secondary">
                {t("forecast.method", formatBp(data.recoveryBp), money(data.usualExpenses))}
            </Typography.Paragraph>
        </>
    );
}
