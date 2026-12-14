import { Alert, Collapse, Space, Table, Tag, Typography } from "antd";
import { useFundDay } from "../funds/api";
import type { DayView } from "../funds/types";
import { useEnvelopes } from "../funds/CoverSelect";
import { errorMessage } from "@/lib/errors.ts";
import { formatMoney } from "@/lib/format.ts";
import { t } from "@/i18n/t.ts";
import { glLabel } from "../funds/CoverSelect";

/** Amount cells on one line. */
const nowrap = () => ({ className: "fms-nowrap" });

type Row = DayView["funds"][number];
type DriverRow = DayView["drivers"][number];

/**
 * Daily cash page (Standard, owner and accountant): where the day's collections go, envelope by envelope. The
 * validated part is written; the rest shows what the collections received so far would give if validated now. Nothing
 * received: every envelope at zero.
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
    const rows = (data?.funds ?? []).filter((f) => f.fundId === null || f.allocated !== 0 || f.pending !== 0
        || f.kind === "PAYROLL" || f.kind === "TAX");

    return (
        <div style={{ marginTop: 16 }}>
            <Typography.Title level={5} style={{ marginBottom: 4 }}>{t("fund.day.title")}</Typography.Title>
            <Typography.Paragraph type="secondary" style={{ marginBottom: 12 }}>
                {total === 0 ? t("fund.day.nothing") : t("fund.day.intro", money(total))}
            </Typography.Paragraph>
            <Table<Row> rowKey={(r) => String(r.fundId ?? "owner")} size="small" pagination={false} loading={day.isPending}
                        dataSource={rows} rowClassName={(r) => (r.fundId === null ? "fms-row-total" : "")}
                        columns={[
                            { title: t("fund.name"), dataIndex: "name",
                                render: (v: string, r) => glLabel(r.number, r.fundId === null ? t("fund.owner") : v) },
                            { title: t("fund.day.validated"), key: "allocated", align: "right", onCell: nowrap, render: (_, r) => money(r.allocated) },
                            { title: t("fund.day.pending"), key: "pending", align: "right", onCell: nowrap, render: (_, r) => (
                                    <Typography.Text type={r.pending > 0 ? undefined : "secondary"}>{money(r.pending)}</Typography.Text>
                                ) },
                            { title: t("fund.day.total"), key: "total", align: "right", onCell: nowrap,
                                render: (_, r) => <Typography.Text strong>{money(r.allocated + r.pending)}</Typography.Text> },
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
                    {t("fund.day.backlog", money(data.backlogBefore))}
                </Typography.Paragraph>
            )}
        </div>
    );
}
