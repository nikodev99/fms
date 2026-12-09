import { useEffect, useRef, useState } from "react";
import { Segmented, Table } from "antd";
import { t } from "@/i18n/t.ts";

export interface BarSeries {
    key: string;
    label: string;
    /** CSS custom property of the series colour (defined in _charts.scss, light and dark). */
    color: string;
    values: number[];
    /** Bars below zero take this colour instead (polarity: a loss). */
    negativeColor?: string;
}

interface Props {
    /** One label per group (months). */
    labels: string[];
    series: BarSeries[];
    /** Formats a value for the tooltip and the table. */
    format: (value: number) => string;
    /** Accessible name of the chart. */
    title: string;
    height?: number;
}

const PAD = { top: 12, right: 8, bottom: 26, left: 52 };
const compact = new Intl.NumberFormat("fr-FR", { notation: "compact", maximumFractionDigits: 1 });

/** Round step for about four grid lines. */
function niceStep(range: number): number {
    if (range <= 0) return 1;
    const raw = range / 4;
    const power = 10 ** Math.floor(Math.log10(raw));
    const n = raw / power;
    return (n <= 1 ? 1 : n <= 2 ? 2 : n <= 5 ? 5 : 10) * power;
}

/** Bar with a 4 px rounded data end and a square end on the baseline. */
function barPath(x: number, w: number, y0: number, y1: number): string {
    const r = Math.min(4, w / 2, Math.abs(y1 - y0));
    if (y1 < y0) { // grows upwards
        return `M${x},${y0}V${y1 + r}Q${x},${y1} ${x + r},${y1}H${x + w - r}Q${x + w},${y1} ${x + w},${y1 + r}V${y0}Z`;
    }
    return `M${x},${y0}V${y1 - r}Q${x},${y1} ${x + r},${y1}H${x + w - r}Q${x + w},${y1} ${x + w},${y1 - r}V${y0}Z`;
}

/**
 * Grouped bars per month, drawn in SVG (no chart library): one axis, recessive grid, legend for two series or more,
 * a tooltip per month on hover, and a table view of the same figures. Values come from the server as they are.
 */
export function MonthBars({ labels, series, format, title, height = 240 }: Props) {
    const [hover, setHover] = useState<number | null>(null);
    const [view, setView] = useState<"chart" | "table">("chart");
    // Drawn at the size of its container, so that the text keeps its size (no scaling of the SVG).
    const box = useRef<HTMLDivElement>(null);
    const [WIDTH, setWidth] = useState(640);
    useEffect(() => {
        const el = box.current;
        if (!el) return undefined;
        const observer = new ResizeObserver(([entry]) => {
            if (entry) setWidth(Math.max(240, Math.round(entry.contentRect.width)));
        });
        observer.observe(el);
        return () => observer.disconnect();
    }, [view]);
    const all = series.flatMap((s) => s.values);
    const max = Math.max(0, ...all);
    const min = Math.min(0, ...all);
    const step = niceStep(max - min);
    const top = Math.ceil(max / step) * step || step;
    const bottom = Math.floor(min / step) * step;
    const plotH = height - PAD.top - PAD.bottom;
    const plotW = WIDTH - PAD.left - PAD.right;
    const y = (v: number) => PAD.top + ((top - v) / (top - bottom)) * plotH;
    const groupW = plotW / Math.max(labels.length, 1);
    const barW = Math.max(2, Math.min(18, (groupW * 0.7 - 2 * (series.length - 1)) / series.length));
    const ticks: number[] = [];
    for (let v = bottom; v <= top + step / 2; v += step) ticks.push(v);

    const legend = series.length > 1 && (
        <div className="fms-chart-legend">
            {series.map((s) => (
                <span key={s.key}><i style={{ background: `var(${s.color})` }} />{s.label}</span>
            ))}
        </div>
    );

    return (
        <div className="fms-chart">
            <div className="fms-chart-head">
                {legend || <span />}
                <Segmented size="small" value={view} onChange={(v) => setView(v as "chart" | "table")}
                           options={[{ value: "chart", label: t("chart.view.chart") }, { value: "table", label: t("chart.view.table") }]} />
            </div>
            {view === "table" ? (
                <Table size="small" pagination={false} rowKey="label" scroll={{ x: 400 }}
                       dataSource={labels.map((label, i) => ({ label, ...Object.fromEntries(series.map((s) => [s.key, s.values[i]])) }))}
                       columns={[{ title: "", dataIndex: "label" }, ...series.map((s) => ({
                           title: s.label, dataIndex: s.key, align: "right" as const, render: (v: number) => format(v),
                       }))]} />
            ) : (
                <div className="fms-chart-plot" ref={box} onMouseLeave={() => setHover(null)}>
                    <svg viewBox={`0 0 ${WIDTH} ${height}`} role="img" aria-label={title}
                         width={WIDTH} height={height} style={{ display: "block" }}>
                        {ticks.map((v) => (
                            <g key={v}>
                                <line x1={PAD.left} x2={WIDTH - PAD.right} y1={y(v)} y2={y(v)}
                                      className={v === 0 ? "fms-chart-baseline" : "fms-chart-grid"} />
                                <text x={PAD.left - 6} y={y(v) + 4} textAnchor="end" className="fms-chart-tick">{compact.format(v)}</text>
                            </g>
                        ))}
                        {labels.map((label, i) => {
                            const gx = PAD.left + i * groupW;
                            const width = series.length * barW + (series.length - 1) * 2;
                            const x0 = gx + (groupW - width) / 2;
                            return (
                                <g key={label}>
                                    {hover === i && <rect x={gx} y={PAD.top} width={groupW} height={plotH} className="fms-chart-hover" />}
                                    {series.map((s, k) => {
                                        const v = s.values[i] ?? 0;
                                        if (v === 0) return null;
                                        const color = v < 0 && s.negativeColor ? s.negativeColor : s.color;
                                        return <path key={s.key} d={barPath(x0 + k * (barW + 2), barW, y(0), y(v))} fill={`var(${color})`} />;
                                    })}
                                    <text x={gx + groupW / 2} y={height - 8} textAnchor="middle" className="fms-chart-tick">{label}</text>
                                    <rect x={gx} y={0} width={groupW} height={height} fill="transparent" onMouseEnter={() => setHover(i)} />
                                </g>
                            );
                        })}
                    </svg>
                    {hover !== null && (
                        <div className="fms-chart-tooltip"
                             style={{ left: PAD.left + (hover + 0.5) * groupW,
                                 transform: hover >= labels.length / 2 ? "translateX(calc(-100% - 12px))" : "translateX(12px)" }}>
                            <strong>{labels[hover]}</strong>
                            {series.map((s) => (
                                <div key={s.key}><i style={{ background: `var(${(s.values[hover] ?? 0) < 0 && s.negativeColor ? s.negativeColor : s.color})` }} />
                                    {s.label} : {format(s.values[hover] ?? 0)}</div>
                            ))}
                        </div>
                    )}
                </div>
            )}
        </div>
    );
}
