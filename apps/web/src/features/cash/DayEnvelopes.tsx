import { Alert, Collapse, Space, Table, Tag, Typography } from "antd";
import { useFundDay } from "../funds/api";
import type { DayView } from "../funds/types";
import { useEnvelopes } from "../funds/CoverSelect";
import { errorMessage } from "@/lib/errors";
import { formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";
import { glLabel } from "../funds/CoverSelect";

/** Amount cells on one line. */
const nowrap = () => ({ className: "fms-nowrap" });

type Row = DayView["funds"][number];
type Part = Row["parts"][number];
type DriverRow = DayView["drivers"][number];

/**
 * Daily cash page (Standard, owner and accountant): where the day's collections go, GL by GL (every GL, ADR SaaS-012).
 * Per GL: what it is owed today (its dues not received yet: days before, today's fixed share, commissions and % of the
 * collections waiting), what the validated collections gave it, what the collections waiting would give if validated
 * now, and what stays owed (carried to the next collections). The Emprunts GL opens on its loans. Nothing received:
 * nothing shared, everything owed stays owed.
 */
export function DayEnvelopes({ date }: { date: string }) {
    const { reader, feature } = useEnvelopes();
    const day = useFundDay(date, reader && feature.entitled);
    if (!reader || !feature.entitled) {
        return null;
    }
    if (day.error) {
        return <Alert type="error" showIcon style={{ marginTop: 16 }} title={errorMessage(day.error)} />;
    }
    const data = day.data;
    const currency = data?.currency ?? "XAF";
    const money = (v: number) => formatMoney(v, currency);
    const total = (data?.validatedReceived ?? 0) + (data?.pendingReceived ?? 0);
    const rows = data?.funds ?? [];
    const owner = (r: Row) => r.fundId === null;
    // with the default mode nothing is carried: the last column is what the day leaves uncovered (ADR SaaS-014)
    const noCarry = data?.mode === "DAY_DUES";
    const remainingTitle = t(noCarry ? "fund.day.uncovered" : "fund.day.remaining");
    const amount = (v: number, strong = false) => (
        <Typography.Text type={v === 0 ? "secondary" : undefined} strong={strong}>{money(v)}</Typography.Text>
    );

    return (
        <div style={{ marginTop: 16 }}>
            <Typography.Title level={5} style={{ marginBottom: 4 }}>{t("fund.day.title")}</Typography.Title>
            <Typography.Paragraph type="secondary" style={{ marginBottom: 12 }}>
                {total === 0 ? t("fund.day.nothing") : t(noCarry ? "fund.day.intro.dayDues" : "fund.day.intro", money(total))}
            </Typography.Paragraph>
            <Table<Row> rowKey={(r) => String(r.fundId ?? "owner")} size="small" pagination={false} loading={day.isPending}
                        dataSource={rows} rowClassName={(r) => (owner(r) ? "fms-row-total" : "")} scroll={{ x: 760 }}
                        expandable={{
                            rowExpandable: (r) => r.parts.length > 0,
                            expandedRowRender: (r) => (
                                <Table<Part> rowKey="loanId" size="small" pagination={false} dataSource={r.parts}
                                             columns={[
                                                 { title: t("fund.day.loan"), dataIndex: "label" },
                                                 { title: t("fund.day.owed"), key: "owed", align: "right", onCell: nowrap, render: (_, p) => amount(p.owed) },
                                                 { title: t("fund.day.validated"), key: "allocated", align: "right", onCell: nowrap, render: (_, p) => amount(p.allocated) },
                                                 { title: t("fund.day.pending"), key: "pending", align: "right", onCell: nowrap, render: (_, p) => amount(p.pending) },
                                                 { title: remainingTitle, key: "remaining", align: "right", onCell: nowrap, render: (_, p) => (
                                                         <Typography.Text type={p.remaining > 0 ? "warning" : "secondary"}>{money(p.remaining)}</Typography.Text>
                                                     ) },
                                             ]} />
                            ),
                        }}
                        columns={[
                            { title: t("fund.name"), dataIndex: "name",
                                render: (v: string, r) => glLabel(r.number, owner(r) ? t("fund.owner") : v) },
                            { title: t("fund.day.owed"), key: "owed", align: "right", onCell: nowrap,
                                render: (_, r) => (owner(r) ? "—" : amount(r.owed)) },
                            { title: t("fund.day.validated"), key: "allocated", align: "right", onCell: nowrap, render: (_, r) => amount(r.allocated) },
                            { title: t("fund.day.pending"), key: "pending", align: "right", onCell: nowrap, render: (_, r) => amount(r.pending) },
                            { title: t("fund.day.total"), key: "total", align: "right", onCell: nowrap,
                                render: (_, r) => amount(r.allocated + r.pending, true) },
                            { title: remainingTitle, key: "remaining", align: "right", onCell: nowrap, render: (_, r) => (owner(r) ? "—" : (
                                    <Typography.Text type={r.remaining > 0 ? "warning" : "secondary"}>{money(r.remaining)}</Typography.Text>
                                )) },
                        ]} />
            {data && data.drivers.length > 0 && (
                <Collapse ghost style={{ marginTop: 8 }} items={[{
                    key: "drivers",
                    label: t("fund.day.byDriver"),
                    children: (
                        <Table<DriverRow> rowKey="driverId" size="small" pagination={false} dataSource={data.drivers} scroll={{ x: 640 }}
                                          columns={[
                                              { title: t("dailyPoint.driver"), dataIndex: "name", render: (v: string, d) => (
                                                      <Space size={6}>{v}{d.validated && <Tag color="green">{t("fund.day.validatedTag")}</Tag>}</Space>
                                                  ) },
                                              { title: t("dailyPoint.received"), key: "received", align: "right", onCell: nowrap, render: (_, d) => money(d.received) },
                                              { title: t("fund.day.commission"), key: "payroll", align: "right", onCell: nowrap,
                                                  render: (_, d) => (d.validated ? "—" : money(d.payroll)) },
                                              { title: t("fund.day.charges"), key: "tax", align: "right", onCell: nowrap,
                                                  render: (_, d) => (d.validated ? "—" : money(d.tax)) },
                                              { title: t("fund.day.rest"), key: "rest", align: "right", onCell: nowrap,
                                                  render: (_, d) => (d.validated ? "—" : money(d.rest)) },
                                          ]} />
                    ),
                }]} />
            )}
            {data && data.backlogBefore > 0 && (
                <Typography.Paragraph type="secondary" style={{ marginTop: 8 }}>
                    {t(data.mode === "DAY_DUES_THEN_LATE" ? "fund.day.backlog.afterDay"
                        : data.mode === "PRIORITY" ? "fund.day.backlog" : "fund.day.backlog.dayDues", money(data.backlogBefore))}
                </Typography.Paragraph>
            )}
        </div>
    );
}
