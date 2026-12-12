import { useEffect, useMemo, useState, type ReactNode } from "react";
import { Area, Bar, Column } from "@ant-design/plots";
import { Empty, Segmented, Table } from "antd";
import { useThemeMode } from "@/app/theme";
import { t } from "@/i18n/t";

/**
 * Charts of the dashboard (@ant-design/plots, ADR SaaS-008), loaded with the dashboard only. One y axis per chart,
 * legend for two series or more, a tooltip on hover, and the same figures as a table. The series colours are the
 * CSS custom properties of _charts.scss (light and dark steps), read when the theme changes.
 */

export type Format = (value: number) => string;

export const compact = new Intl.NumberFormat("fr-FR", { notation: "compact", maximumFractionDigits: 1 });

function cssColor(name: string): string {
    return getComputedStyle(document.documentElement).getPropertyValue(name).trim() || "#888";
}

/** Series colours and G2 theme of the current light / dark mode. */
export function useChartTheme(...names: string[]) {
    const { dark } = useThemeMode();
    const key = names.join(",");
    const [colors, setColors] = useState<string[]>(() => names.map(cssColor));
    useEffect(() => {
        // the data-theme attribute is switched by the theme provider: read the colours once it is applied
        const id = requestAnimationFrame(() => setColors(key.split(",").map(cssColor)));
        return () => cancelAnimationFrame(id);
    }, [dark, key]);
    const theme = useMemo(() => ({ type: dark ? "classicDark" : "classic", view: { viewFill: "transparent" } }), [dark]);
    return { colors, theme };
}

/** Chart or table of the same figures. */
export function Frame({ chart, table, empty }: { chart: ReactNode; table: ReactNode; empty?: boolean }) {
    const [view, setView] = useState<"chart" | "table">("chart");
    return (
        <div className="fms-chart">
            <div className="fms-chart-head">
                <span />
                <Segmented size="small" value={view} onChange={(v) => setView(v as "chart" | "table")}
                           options={[{ value: "chart", label: t("chart.view.chart") }, { value: "table", label: t("chart.view.table") }]} />
            </div>
            {empty ? <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={t("dashboard.none")} /> : view === "chart" ? chart : table}
        </div>
    );
}

export interface MonthSeries {
    key: string;
    label: string;
    values: number[];
}

/** Table of months × series. */
export function MonthTable({ labels, series, format }: { labels: string[]; series: MonthSeries[]; format: Format }) {
    return (
        <Table size="small" pagination={false} rowKey="label" scroll={{ x: 360 }}
               dataSource={labels.map((label, i) => ({ label, ...Object.fromEntries(series.map((s) => [s.key, s.values[i]])) }))}
               columns={[{ title: "", dataIndex: "label" }, ...series.map((s) => ({
                   title: s.label, dataIndex: s.key, align: "right" as const, render: (v: number) => format(v),
               }))]} />
    );
}

export function rows(labels: string[], series: MonthSeries[]) {
    return series.flatMap((s) => labels.map((month, i) => ({ month, series: s.label, value: s.values[i] ?? 0 })));
}

export const HEIGHT = 240;
/** Month labels kept horizontal; the library hides some when they would overlap. */
export const X_AXIS = { title: false, labelAutoRotate: false, labelAutoHide: true } as const;

/** Expected and received per month, side by side. */
export function CollectionsChart({ labels, expected, received, format }:
                                 { labels: string[]; expected: number[]; received: number[]; format: Format }) {
    const { colors, theme } = useChartTheme("--fms-series-expected", "--fms-series-received");
    const series: MonthSeries[] = [
        { key: "expected", label: t("dashboard.series.expected"), values: expected },
        { key: "received", label: t("dashboard.series.received"), values: received },
    ];
    return (
        <Frame table={<MonthTable labels={labels} series={series} format={format} />} chart={
                                                                                          <Column data={rows(labels, series)} xField="month" yField="value" colorField="series" group height={HEIGHT}
                                                                                                  theme={theme} scale={{ color: { range: colors } }} style={{ maxWidth: 14, radiusTopLeft: 4, radiusTopRight: 4 }}
                                                                                                  axis={{ y: { labelFormatter: (v: number) => compact.format(v), title: false }, x: X_AXIS }}
                                                                                                  legend={{ color: { position: "top", layout: { justifyContent: "flex-start" } } }}
                                                                                                  tooltip={{ items: [{ channel: "y", valueFormatter: format }] }} />
                                                                                      } />
    );
}

/** Operating result per month: a gain and a loss in their own colours, one series (no legend). */
export function ResultChart({ labels, values, format }: { labels: string[]; values: number[]; format: Format }) {
    const { colors, theme } = useChartTheme("--fms-series-positive", "--fms-series-negative");
    const gain = t("dashboard.series.gain");
    const loss = t("dashboard.series.loss");
    const data = labels.map((month, i) => ({ month, value: values[i] ?? 0, sign: (values[i] ?? 0) < 0 ? loss : gain }));
    return (
        <Frame table={<MonthTable labels={labels} series={[{ key: "result", label: t("dashboard.series.result"), values }]}
                                  format={format} />} chart={
                                                          <Column data={data} xField="month" yField="value" colorField="sign" height={HEIGHT} theme={theme}
                                                                  scale={{ color: { domain: [gain, loss], range: colors } }} legend={false}
                                                                  style={{ maxWidth: 18, radiusTopLeft: 4, radiusTopRight: 4 }}
                                                                  axis={{ y: { labelFormatter: (v: number) => compact.format(v), title: false }, x: X_AXIS }}
                                                                  tooltip={{ title: "month", items: [{ channel: "y", name: t("dashboard.series.result"), valueFormatter: format }] }} />
                                                      } />
    );
}

/** Money in and out per month (internal transfers excluded), as two overlapping areas. */
export function CashChart({ labels, cashIn, cashOut, format }:
                          { labels: string[]; cashIn: number[]; cashOut: number[]; format: Format }) {
    const { colors, theme } = useChartTheme("--fms-series-in", "--fms-series-out");
    const series: MonthSeries[] = [
        { key: "in", label: t("dashboard.series.cashIn"), values: cashIn },
        { key: "out", label: t("dashboard.series.cashOut"), values: cashOut },
    ];
    return (
        <Frame table={<MonthTable labels={labels} series={series} format={format} />} chart={
                                                                                          <Area data={rows(labels, series)} xField="month" yField="value" colorField="series" height={HEIGHT} theme={theme}
                                                                                                stack={false} shapeField="smooth" scale={{ color: { range: colors } }}
                                                                                                style={{ fillOpacity: 0.18 }} line={{ style: { lineWidth: 2 } }}
                                                                                                axis={{ y: { labelFormatter: (v: number) => compact.format(v), title: false }, x: X_AXIS }}
                                                                                                legend={{ color: { position: "top", layout: { justifyContent: "flex-start" } } }}
                                                                                                tooltip={{ items: [{ channel: "y", valueFormatter: format }] }} />
                                                                                      } />
    );
}

export interface CategoryLine {
    key: string;
    label: string;
    side: "revenue" | "expense";
    amount: number;
}

/** The six largest revenue and expense lines of the month, as horizontal bars (revenue first). */
export function CategoryChart({ lines, format }: { lines: CategoryLine[]; format: Format }) {
    const { colors, theme } = useChartTheme("--fms-series-in", "--fms-series-out");
    const revenue = t("dashboard.series.revenue");
    const expense = t("dashboard.series.expense");
    const data = lines.map((l) => ({ ...l, sideLabel: l.side === "revenue" ? revenue : expense }));
    return (
        <Frame empty={lines.length === 0} table={
                                              <Table size="small" pagination={false} rowKey="key" dataSource={lines} columns={[
                                                  { title: t("dashboard.category"), dataIndex: "label" },
                                                  { title: t("dashboard.side"), dataIndex: "side", render: (v: CategoryLine["side"]) => (v === "revenue" ? revenue : expense) },
                                                  { title: t("dashboard.amount"), dataIndex: "amount", align: "right", render: (v: number) => format(v) },
                                              ]} />
                                          } chart={
                                                <Bar data={data} xField="key" yField="amount" colorField="sideLabel" height={Math.max(160, lines.length * 30 + 48)}
                                                     theme={theme} scale={{ color: { domain: [revenue, expense], range: colors }, x: { padding: 0.35 } }}
                                                     style={{ radiusTopLeft: 4, radiusTopRight: 4, maxWidth: 16 }}
                                                     axis={{ x: { title: false, labelFormatter: (k: string) => data.find((d) => d.key === k)?.label ?? k },
                                                         y: { labelFormatter: (v: number) => compact.format(v), title: false } }}
                                                     legend={{ color: { position: "top", layout: { justifyContent: "flex-start" } } }}
                                                     tooltip={{ title: (d: { label: string }) => d.label, items: [{ channel: "y", valueFormatter: format }] }} />
                                            } />
    );
}
