import { useState, type ReactNode } from "react";
import { Alert, Button, Drawer, Progress, Segmented, Space, Table, Tabs, Tag, Tooltip, Typography,
    type TableColumnsType } from "antd";
import { SettingOutlined } from "@ant-design/icons";
import { getRouteApi } from "@tanstack/react-router";
import { useQueryClient } from "@tanstack/react-query";
import { useForecast, useVehicleEconomics } from "./api.ts";
import { PLANNING_TABS, SCENARIOS, type EconomicsRow, type PlanningTab, type ProjectionRow, type Scenario,
    type Signal } from "./types";
import { monthLabel } from "./format.ts";
import { AssumptionsSection } from "./AssumptionsSection";
import { ExpansionTab, FinancingTab } from "./PlanningForms";
import { ChartSlot, Intro, ScenarioLines, ScenarioName } from "./shared";
import { Kpi, Kpis } from "@/components/finance/Kpi";
import { PlanLock, useFeature } from "../settings/access";
import type { SettingsFeature } from "../settings/api";
import { errorMessage } from "@/lib/errors";
import { formatBp, formatDate, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

const nowrap = () => ({ className: "fms-nowrap" });

const FEATURE: Record<PlanningTab, SettingsFeature> = {
    forecast: "advanced_forecasting",
    vehicles: "vehicle_economics",
    expansion: "fleet_simulation",
    financing: "financing_analysis",
};

const route = getRouteApi("/app/planning");

/** Analysis › Planning (Premium, ADR SaaS-013): owner and accountant; each tab has its own feature. */
export function PlanningPage() {
    const search = route.useSearch();
    const navigate = route.useNavigate();
    const tab: PlanningTab = search.tab ?? "forecast";
    const items = PLANNING_TABS.map((key) => ({
        key,
        label: <Space size={6}>{t(`planning.tab.${key}`)}<PlanLock feature={FEATURE[key]} /></Space>,
        children: <Gate feature={FEATURE[key]} tab={key} />,
    }));
    return (
        <div className="fms-panel">
            <Tabs activeKey={tab} items={items} destroyOnHidden
                  onChange={(k) => void navigate({ to: "/planning", search: { tab: k === "forecast" ? undefined : (k as PlanningTab) } })} />
        </div>
    );
}

/** The tool, or what it does and the plan that unlocks it. */
function Gate({ feature, tab }: { feature: SettingsFeature; tab: PlanningTab }) {
    const access = useFeature(feature);
    if (access.loading) {
        return null;
    }
    if (!access.entitled) {
        return (
            <Alert type="info" showIcon title={<Space>{t(`planning.${tab}.title`)}<PlanLock feature={feature} /></Space>}
                   description={t(`planning.${tab}.locked`)} />
        );
    }
    switch (tab) {
        case "forecast":
            return <ForecastTab />;
        case "vehicles":
            return <VehiclesTab />;
        case "expansion":
            return <ExpansionTab />;
        case "financing":
            return <FinancingTab />;
    }
}

// ---------------------------------------------------------------------------------------------- forecast

function ForecastTab() {
    const [horizon, setHorizon] = useState(6);
    const [scenario, setScenario] = useState<Scenario>("BASE");
    const [editing, setEditing] = useState(false);
    const client = useQueryClient();
    const forecast = useForecast(horizon, true);
    const data = forecast.data;
    const currency = data?.currency ?? "XAF";
    const money = (v: number) => formatMoney(v, currency);
    const of = (s: Scenario) => data?.scenarios.find((r) => r.scenario === s);
    const prudent = of("PRUDENT");
    const base = of("BASE");
    const optimistic = of("OPTIMISTIC");
    const shown = of(scenario);
    const assumption = data?.assumptions.find((a) => a.scenario === scenario);

    const columns: TableColumnsType<ProjectionRow> = [
        { title: t("planning.month"), dataIndex: "month", onCell: nowrap, render: (m: string) => <Typography.Text strong>{monthLabel(m)}</Typography.Text> },
        { title: t("planning.collections"), dataIndex: "collections", align: "right", onCell: nowrap, render: money },
        { title: t("planning.salaries"), dataIndex: "salaries", align: "right", onCell: nowrap, render: (v: number) => money(-v) },
        { title: t("planning.operating"), dataIndex: "operating", align: "right", onCell: nowrap, render: (v: number) => money(-v) },
        { title: t("planning.loans"), dataIndex: "loans", align: "right", onCell: nowrap, render: (v: number) => money(-v) },
        { title: t("planning.net"), dataIndex: "net", align: "right", onCell: nowrap, render: (v: number) => (
                <Typography.Text type={v < 0 ? "danger" : "success"}>{money(v)}</Typography.Text>) },
        { title: t("planning.closing"), dataIndex: "closing", align: "right", onCell: nowrap, render: (v: number) => (
                <Typography.Text strong type={v < 0 ? "danger" : undefined}>{money(v)}</Typography.Text>) },
    ];

    return (
        <>
            <Intro>{t("planning.forecast.intro")}</Intro>
            <div className="fms-toolbar">
                <Segmented value={horizon} onChange={(v) => setHorizon(v as number)}
                           options={[3, 6, 12].map((h) => ({ value: h, label: t("planning.horizon.months", h) }))} />
                <Button icon={<SettingOutlined />} onClick={() => setEditing(true)}>{t("planning.assumptions.open")}</Button>
            </div>
            {forecast.error && <Alert type="error" showIcon title={errorMessage(forecast.error)} />}
            {data && prudent && base && optimistic && (
                <>
                    {prudent.firstNegative && (
                        <Alert type={base.firstNegative ? "error" : "warning"} showIcon style={{ marginBottom: 12 }}
                               title={base.firstNegative
                                   ? t("planning.forecast.short.base", monthLabel(base.firstNegative), money(base.minimum))
                                   : t("planning.forecast.short.prudent", monthLabel(prudent.firstNegative), money(prudent.minimum))} />
                    )}
                    <Kpis>
                        <Kpi label={t("planning.opening")} value={money(data.opening)}
                             caption={data.reserved === null ? t("planning.opening.caption") : t("planning.reserved", money(data.reserved))} />
                        <Kpi label={<ScenarioName scenario="PRUDENT" />} value={money(prudent.closing)}
                             tone={prudent.minimum < 0 ? "negative" : undefined}
                             caption={t("planning.lowest", money(prudent.minimum))} />
                        <Kpi label={<ScenarioName scenario="BASE" />} value={money(base.closing)}
                             tone={base.minimum < 0 ? "negative" : base.closing >= data.opening ? "positive" : undefined}
                             caption={t("planning.lowest", money(base.minimum))} />
                        <Kpi label={<ScenarioName scenario="OPTIMISTIC" />} value={money(optimistic.closing)}
                             tone={optimistic.minimum < 0 ? "negative" : undefined}
                             caption={t("planning.lowest", money(optimistic.minimum))} />
                    </Kpis>
                    <Typography.Title level={5}>{t("planning.forecast.chart", horizon)}</Typography.Title>
                    <ChartSlot>
                        <ScenarioLines months={base.rows.map((r) => r.month)} format={money}
                                       series={Object.fromEntries(data.scenarios.map((s) => [s.scenario, s.rows.map((r) => r.closing)]))} />
                    </ChartSlot>
                    <div className="fms-toolbar" style={{ marginTop: 16 }}>
                        <Segmented value={scenario} onChange={(v) => setScenario(v as Scenario)}
                                   options={SCENARIOS.map((s) => ({ value: s, label: <ScenarioName scenario={s} /> }))} />
                        {assumption && (
                            <Typography.Text type="secondary">
                                {t("planning.assumption.line", formatBp(assumption.collectionsBp, 0), formatBp(assumption.costsBp, 0))}
                            </Typography.Text>
                        )}
                    </div>
                </>
            )}
            <Table<ProjectionRow> rowKey="month" size="middle" columns={columns} dataSource={shown?.rows ?? []}
                                  loading={forecast.isPending || forecast.isFetching} pagination={false} scroll={{ x: 900 }} />
            {data && (
                <Typography.Paragraph type="secondary" style={{ marginTop: 12 }}>
                    {t("planning.forecast.basis", formatDate(data.today), formatBp(data.rateBp, 1), money(data.monthlyExpenses))}
                </Typography.Paragraph>
            )}
            <Drawer open={editing} onClose={() => setEditing(false)} title={t("planning.assumptions.title")} size={520} destroyOnHidden>
                <AssumptionsSection onSaved={() => void client.invalidateQueries({ queryKey: ["planning"] })} />
            </Drawer>
        </>
    );
}

// ---------------------------------------------------------------------------------------------- vehicles

const SIGNAL_COLOR: Record<Signal, string> = {
    REPAIR_THRESHOLD: "orange",
    LOSS_MAKING: "red",
    BELOW_BREAK_EVEN: "gold",
    NO_PAYBACK: "volcano",
};

function VehiclesTab() {
    const report = useVehicleEconomics(true);
    const data = report.data;
    const currency = data?.currency ?? "XAF";
    const money = (v: number | null) => (v === null ? "—" : formatMoney(v, currency));
    const rows = data?.rows ?? [];
    const below = rows.filter((r) => r.signals.includes("BELOW_BREAK_EVEN")).length;
    const priced = rows.filter((r) => r.purchasePrice !== null);
    const recovered = priced.filter((r) => r.recovered).length;
    const review = rows.filter((r) => r.signals.includes("REPAIR_THRESHOLD") || r.signals.includes("NO_PAYBACK")).length;

    const days = (v: number) => new Intl.NumberFormat("fr-FR", { maximumFractionDigits: 1 }).format(v);
    const two = (main: ReactNode, sub: ReactNode) => (
        <div className="fms-two-lines">
            <div>{main}</div>
            <Typography.Text type="secondary">{sub}</Typography.Text>
        </div>
    );
    const columns: TableColumnsType<EconomicsRow> = [
        { title: t("report.vehicle"), dataIndex: "registration", fixed: "left",
            render: (v: string) => <Typography.Text strong>{v}</Typography.Text> },
        { title: t("planning.v.average"), key: "average", align: "right", onCell: nowrap,
            render: (_, r) => two(money(r.averageDaily), t("planning.v.daysPerMonth", days(r.daysPerMonth))) },
        { title: <Tooltip title={t("planning.v.breakEven.help")}>{t("planning.v.breakEven")}</Tooltip>, key: "be",
            align: "right", onCell: nowrap, render: (_, r) => two(
                <Typography.Text strong type={r.signals.includes("BELOW_BREAK_EVEN") ? "danger" : undefined}>
                    {money(r.breakEvenDaily)}
                </Typography.Text>,
                <Tooltip title={t("planning.v.cashBreakEven.help")}>{t("planning.v.cashBreakEven.short", money(r.cashBreakEvenDaily))}</Tooltip>) },
        { title: t("planning.v.monthlyProfit"), key: "mp", align: "right", onCell: nowrap, render: (_, r) => two(
                <Typography.Text type={r.monthlyProfit < 0 ? "danger" : "success"}>{money(r.monthlyProfit)}</Typography.Text>,
                t("planning.v.lifetime", money(r.lifetimeProfit))) },
        { title: t("planning.v.roi"), key: "roi", align: "right", onCell: nowrap, render: (_, r) => (
                r.roiBp === null ? "—" : two(formatBp(r.roiBp, 0), t("planning.v.perYear", formatBp(r.annualRoiBp, 0)))) },
        { title: t("planning.v.payback"), key: "payback", width: 230, render: (_, r) => <Payback row={r} money={money} /> },
        { title: t("planning.v.signals"), key: "signals", render: (_, r) => (r.signals.length === 0
                ? <Typography.Text type="secondary">—</Typography.Text>
                : <Space size={[4, 4]} wrap>{r.signals.map((s) => <Tag key={s} color={SIGNAL_COLOR[s]}>{t(`planning.signal.${s}`)}</Tag>)}</Space>) },
    ];

    return (
        <>
            <Intro>{data ? t(data.partial ? "planning.vehicles.intro.partial" : "planning.vehicles.intro",
                monthLabel(data.from), monthLabel(data.to), monthLabel(data.since)) : t("planning.vehicles.title")}</Intro>
            {report.error && <Alert type="error" showIcon title={errorMessage(report.error)} />}
            {data && (
                <Kpis>
                    <Kpi label={t("planning.v.kpi.below")} value={`${below} / ${rows.length}`} tone={below > 0 ? "warning" : "positive"}
                         caption={t("planning.v.kpi.below.caption")} />
                    <Kpi label={t("planning.v.kpi.recovered")} value={`${recovered} / ${priced.length}`}
                         caption={t("planning.v.kpi.recovered.caption")} />
                    <Kpi label={t("planning.v.kpi.review")} value={review} tone={review > 0 ? "negative" : undefined}
                         caption={t("planning.v.kpi.review.caption")} />
                </Kpis>
            )}
            <Table<EconomicsRow> rowKey="vehicleId" size="middle" columns={columns} dataSource={rows}
                                 loading={report.isPending || report.isFetching} pagination={false} scroll={{ x: 1100 }} />
            <Typography.Paragraph type="secondary" style={{ marginTop: 12 }}>{t("planning.vehicles.method")}</Typography.Paragraph>
        </>
    );
}

/** How much of the purchase price the profit since the start has repaid, and when the rest will be. */
function Payback({ row, money }: { row: EconomicsRow; money: (v: number | null) => string }) {
    if (row.purchasePrice === null || row.roiBp === null) {
        return <Typography.Text type="secondary">{t("planning.v.noPrice")}</Typography.Text>;
    }
    const percent = Math.max(0, Math.min(100, row.roiBp / 100));
    const caption = row.recovered ? t("planning.v.recovered")
        : row.monthsToPayback === null ? t("planning.v.never")
            : t("planning.v.monthsLeft", row.monthsToPayback);
    return (
        <div>
            <Typography.Text style={{ fontSize: 12 }}>{t("planning.v.ofPrice", formatBp(row.roiBp, 0), money(row.purchasePrice))}</Typography.Text>
            <Progress percent={percent} size="small" showInfo={false} status={row.recovered ? "success" : "normal"} />
            <Typography.Text type={row.monthsToPayback === null && !row.recovered ? "danger" : "secondary"} style={{ fontSize: 12 }}>
                {caption}
            </Typography.Text>
        </div>
    );
}
