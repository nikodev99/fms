import { useState } from "react";
import dayjs from "dayjs";
import { Alert, DatePicker, Empty, Space, Spin, Tooltip, Typography } from "antd";
import { useCalendar } from "./api";
import { CALENDAR_STATES, STATE_COLORS, type CalendarRow } from "./types";
import { Kpi, Kpis } from "@/components/finance/Kpi";
import { errorMessage } from "@/lib/errors";
import { API_DATE_FORMAT, formatDate, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

function rate(bp: number | null): string {
    return bp === null ? t("common.none") : `${new Intl.NumberFormat("fr-FR", { maximumFractionDigits: 1 }).format(bp / 100)} %`;
}

/**
 * Month calendar of the collections (desktop CollectionCalendarScreen): one row per driver, a cell per day coloured
 * by state (paid in full, partial, missed, exempted, rest…). Computed by the server with the shared rules.
 */
export function CalendarTab() {
    const [month, setMonth] = useState(dayjs().startOf("month"));
    const from = month.format(API_DATE_FORMAT);
    const to = month.endOf("month").format(API_DATE_FORMAT);
    const calendar = useCalendar(from, to);
    const data = calendar.data;
    const days = Array.from({ length: month.daysInMonth() }, (_, i) => month.add(i, "day"));

    const cell = (row: CalendarRow, i: number) => {
        const c = row.cells[i];
        if (!c || c.state === "NONE") return <div className="fms-calendar-cell" />;
        return (
            <Tooltip title={<span style={{ whiteSpace: "pre-line" }}>{t("calendar.cell.tooltip", formatDate(c.date),
                t(`enum.CalendarState.${c.state}`), formatMoney(c.expected, data!.currency), formatMoney(c.received, data!.currency))}</span>}>
                <div className="fms-calendar-cell" style={{ background: STATE_COLORS[c.state] }} />
            </Tooltip>
        );
    };

    return (
        <>
            <div className="fms-toolbar">
                <DatePicker picker="month" value={month} allowClear={false} format="MMMM YYYY"
                            onChange={(m) => m && setMonth(m.startOf("month"))} />
            </div>
            {calendar.error && <Alert type="error" showIcon title={errorMessage(calendar.error)} />}
            {data && (
                <Kpis>
                    <Kpi label={t("calendar.kpi.expected")} value={formatMoney(data.summary.expected, data.currency)}
                         caption={t("calendar.kpi.expected.caption", data.summary.workedDays)} />
                    <Kpi label={t("calendar.kpi.received")} value={formatMoney(data.summary.received, data.currency)}
                         caption={t("calendar.kpi.received.caption", data.summary.entries)} />
                    <Kpi label={t("calendar.kpi.rate")} value={rate(data.summary.rateBp)}
                         caption={t("calendar.kpi.rate.caption", rate(data.objectiveBp))}
                         tone={data.summary.rateBp !== null && data.summary.rateBp < data.objectiveBp ? "warning" : "positive"} />
                    <Kpi label={t("calendar.kpi.missing")} value={formatMoney(data.summary.missing, data.currency)}
                         caption={t("calendar.kpi.missing.caption", data.summary.exemptDays)}
                         tone={data.summary.missing > 0 ? "negative" : undefined} />
                </Kpis>
            )}
            <Spin spinning={calendar.isFetching}>
                {data && data.rows.length === 0 ? <Empty description={t("calendar.empty")} /> : data && (
                    <div className="fms-calendar">
                        <table>
                            <thead>
                            <tr>
                                <th className="fms-calendar-driver">{t("calendar.driver")}</th>
                                {days.map((d) => <th key={d.date()}>{d.date()}</th>)}
                                <th>{t("calendar.expected")}</th>
                                <th>{t("calendar.total")}</th>
                                <th>{t("calendar.rate")}</th>
                            </tr>
                            </thead>
                            <tbody>
                            {data.rows.map((r) => (
                                <tr key={r.driverId}>
                                    <td className="fms-calendar-driver">
                                        <Typography.Text strong type={r.belowObjective ? "danger" : undefined}>{r.label}</Typography.Text>
                                    </td>
                                    {days.map((_, i) => <td key={i}>{cell(r, i)}</td>)}
                                    <td className="fms-calendar-total">{formatMoney(r.expected, data.currency)}</td>
                                    <td className="fms-calendar-total">{formatMoney(r.received, data.currency)}</td>
                                    <td className="fms-calendar-total">{rate(r.rateBp)}</td>
                                </tr>
                            ))}
                            </tbody>
                        </table>
                    </div>
                )}
            </Spin>
            <Space className="fms-legend" wrap>
                {CALENDAR_STATES.filter((s) => s !== "NONE").map((s) => (
                    <span key={s}><i style={{ background: STATE_COLORS[s] }} />{t(`enum.CalendarState.${s}`)}</span>
                ))}
            </Space>
        </>
    );
}
