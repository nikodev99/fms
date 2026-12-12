import { Bar, Column } from "@ant-design/plots";
import { Table } from "antd";
import { Frame, HEIGHT, MonthTable, X_AXIS, compact, rows, useChartTheme, type Format, type MonthSeries }
    from "../dashboard/DashboardCharts";
import { t } from "@/i18n/t.ts";

/**
 * Charts of the Standard reports, same rules as the dashboard's: one y axis, a legend from two series, a tooltip on
 * hover and the same figures as a table.
 */

/** Profit of each vehicle over the period, best first: a gain and a loss in their own colours (one series). */
export function VehicleProfitChart({ vehicles, format }:
                                   { vehicles: { registration: string; profit: number }[]; format: Format }) {
    const { colors, theme } = useChartTheme("--fms-series-positive", "--fms-series-negative");
    const gain = t("dashboard.series.gain");
    const loss = t("dashboard.series.loss");
    const data = vehicles.map((v) => ({ ...v, sign: v.profit < 0 ? loss : gain }));
    return (
        <Frame empty={vehicles.length === 0} table={
                                                 <Table size="small" pagination={false} rowKey="registration" dataSource={vehicles} columns={[
                                                     { title: t("report.vehicle"), dataIndex: "registration" },
                                                     { title: t("report.profit"), dataIndex: "profit", align: "right", render: (v: number) => format(v) },
                                                 ]} />
                                             } chart={
                                                   <Bar data={data} xField="registration" yField="profit" colorField="sign" legend={false}
                                                        height={Math.max(160, vehicles.length * 30 + 48)} theme={theme}
                                                        scale={{ color: { domain: [gain, loss], range: colors }, x: { padding: 0.35 } }}
                                                        style={{ radiusTopLeft: 4, radiusTopRight: 4, maxWidth: 16 }}
                                                        axis={{ x: { title: false }, y: { labelFormatter: (v: number) => compact.format(v), title: false } }}
                                                        tooltip={{ title: "registration", items: [{ channel: "y", name: t("report.profit"), valueFormatter: format }] }} />
                                               } />
    );
}

/** A figure per month of this year against the same months of last year, side by side. */
export function YearCompareChart({ labels, previous, current, previousLabel, currentLabel, format }: {
    labels: string[];
    previous: number[];
    current: number[];
    previousLabel: string;
    currentLabel: string;
    format: Format;
}) {
    const { colors, theme } = useChartTheme("--fms-series-expected", "--fms-series-received");
    const series: MonthSeries[] = [
        { key: "previous", label: previousLabel, values: previous },
        { key: "current", label: currentLabel, values: current },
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
