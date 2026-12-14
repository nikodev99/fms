import { Line } from "@ant-design/plots";
import { Table } from "antd";
import { Frame, HEIGHT, X_AXIS, compact, useChartTheme, type Format } from "../dashboard/DashboardCharts";
import { SCENARIOS, type Scenario } from "./types";
import { monthLabel } from "./format.ts";
import { t } from "@/i18n/t.ts";

/**
 * One line per scenario (prudent, base, optimistic: always the same colours), one y axis, the zero line drawn, a
 * crosshair tooltip and the same figures as a table (dataviz rules of the dashboard, ADR SaaS-008).
 */
export function ScenarioLines({ months, series, format }: {
    months: string[];
    series: Partial<Record<Scenario, (number | null)[]>>;
    format: Format;
}) {
    const { colors, theme } = useChartTheme("--fms-series-prudent", "--fms-series-base", "--fms-series-optimistic",
        "--fms-series-zero");
    const present = SCENARIOS.filter((s) => series[s]);
    const names = present.map((s) => t(`planning.scenario.${s}`));
    const range = present.map((s) => colors[SCENARIOS.indexOf(s)]);
    const data = present.flatMap((s) => months.map((m, i) => ({ month: monthLabel(m), series: t(`planning.scenario.${s}`),
        value: series[s]?.[i] ?? null })).filter((d) => d.value !== null));
    return (
        <Frame empty={months.length === 0} table={
           <Table size="small" pagination={false} rowKey="month" scroll={{ x: 360 }}
                      dataSource={months.map((m, i) => ({ month: m, ...Object.fromEntries(present.map((s) => [s, series[s]?.[i] ?? null])) }))}
                      columns={[{ title: "", dataIndex: "month", render: (m: string) => monthLabel(m) },
                          ...present.map((s) => ({ title: t(`planning.scenario.${s}`), dataIndex: s, align: "right" as const,
                              render: (v: number | null) => (v === null ? "—" : format(v)) }))]} />
           } chart={
                 <Line data={data} xField="month" yField="value" colorField="series" height={HEIGHT} theme={theme}
                       scale={{ color: { domain: names, range } }}
                       style={{ lineWidth: 2 }}
                       axis={{ y: { labelFormatter: (v: number) => compact.format(v), title: false }, x: X_AXIS }}
                       legend={{ color: { position: "top", layout: { justifyContent: "flex-start" } } }}
                       annotations={[{ type: "lineY", data: [0], style: { stroke: colors[3], lineDash: [4, 4], lineWidth: 1 } }]}
                       interaction={{ tooltip: { crosshairs: true } }}
                       tooltip={{ items: [{ channel: "y", valueFormatter: format }] }} />
             } />
    );
}
