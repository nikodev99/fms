import { useEffect, useMemo, useState } from "react";
import dayjs from "dayjs";
import { Alert, App, Button, DatePicker, Empty, Input, Modal, Select, Space, Table, Tag, Typography, type TableColumnsType } from "antd";
import { CheckOutlined } from "@ant-design/icons";
import { useDailyPoint, useValidatePoint } from "../collections/api";
import type { DaySituation, PointDecision, PointRow } from "../collections/types";
import { Kpi, Kpis } from "@/components/finance/Kpi";
import { Amount } from "@/components/finance/Amount";
import { ApiError } from "@/lib/api";
import { errorMessage } from "@/lib/errors";
import { API_DATE_FORMAT, DATE_FORMAT, formatDate, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";
import { DayEnvelopes } from "./DayEnvelopes";

type Decisions = Record<number, { situation: DaySituation; reason: string }>;

/**
 * Daily point (desktop DailyPointScreen): for the day, each driver's expected and received amounts. Validating
 * freezes them and carries the difference to his account; an exemption (breakdown, rest granted) needs a reason.
 */
export function DailyPointTab() {
    const { message } = App.useApp();
    const [date, setDate] = useState(dayjs().format(API_DATE_FORMAT));
    const day = useDailyPoint(date);
    const validate = useValidatePoint();
    const [decisions, setDecisions] = useState<Decisions>({});
    const [confirming, setConfirming] = useState(false);
    const [error, setError] = useState<string | null>(null);
    const data = day.data;
    const rows = data?.rows ?? [];
    const pending = rows.filter((r) => !r.validated);

    // An unavailable vehicle proposes the exemption (as the desktop), the cashier can change it.
    useEffect(() => {
        const next: Decisions = {};
        for (const r of data?.rows ?? []) {
            if (!r.validated && r.vehicleUnavailable) {
                next[r.driverId] = { situation: "EXEMPT", reason: t("dailyPoint.reason.vehicleUnavailable") };
            }
        }
        setDecisions(next);
        setError(null);
    }, [data?.date, data?.rows.length]);

    const decide = (driverId: number, patch: Partial<{ situation: DaySituation; reason: string }>) =>
        setDecisions((d) => ({ ...d, [driverId]: { situation: "NORMAL", reason: "", ...d[driverId], ...patch } }));
    const situationOf = (r: PointRow): DaySituation => (r.validated ? r.situation : decisions[r.driverId]?.situation ?? "NORMAL");
    const shortages = useMemo(() => pending.filter((r) => situationOf(r) === "NORMAL" && r.difference < 0).length,
        [pending, decisions]);

    const columns: TableColumnsType<PointRow> = [
        { title: t("dailyPoint.driver"), dataIndex: "driverName", render: (v: string) => <Typography.Text strong>{v}</Typography.Text> },
        { title: t("dailyPoint.vehicle"), dataIndex: "registration", render: (v: string | null, r) => (
                <Space size={6}>{v ?? t("common.none")}{r.vehicleUnavailable && <Tag color="orange">{t("dailyPoint.unavailable")}</Tag>}</Space>
            ) },
        { title: t("dailyPoint.expected"), key: "expected", align: "right", render: (_, r) => {
                const exempt = situationOf(r) === "EXEMPT";
                return <Typography.Text delete={!r.validated && exempt && r.plannedExpected > 0}>
                    {formatMoney(r.validated ? r.expected : r.plannedExpected, data?.currency ?? "XAF")}</Typography.Text>;
            } },
        { title: t("dailyPoint.received"), dataIndex: "received", align: "right",
            render: (v: number) => formatMoney(v, data?.currency ?? "XAF") },
        { title: t("dailyPoint.difference"), key: "difference", align: "right", render: (_, r) => (
                // exempted before validation: nothing expected, the difference is what he paid
                <Amount value={!r.validated && situationOf(r) === "EXEMPT" ? r.received : r.difference}
                        currency={data?.currency ?? "XAF"} signed />
            ) },
        { title: t("dailyPoint.situation"), key: "situation", width: 340, render: (_, r) => {
                if (r.validated || !data?.canValidate) {
                    return (
                        <Space orientation="vertical" size={0}>
                            <Tag color={r.situation === "EXEMPT" ? "blue" : "default"}>{t(`enum.DaySituation.${r.situation}`)}</Tag>
                            {r.reason && <Typography.Text type="secondary" style={{ fontSize: 12 }}>{r.reason}</Typography.Text>}
                        </Space>
                    );
                }
                const d = decisions[r.driverId];
                return (
                    <Space orientation="vertical" size={4} style={{ width: "100%" }}>
                        <Select size="small" style={{ width: 140 }} value={d?.situation ?? "NORMAL"}
                                onChange={(v: DaySituation) => decide(r.driverId, { situation: v })}
                                options={(["NORMAL", "EXEMPT"] as const).map((x) => ({ value: x, label: t(`enum.DaySituation.${x}`) }))} />
                        {d?.situation === "EXEMPT" && (
                            <Input size="small" maxLength={300} placeholder={t("dailyPoint.exemptReason")} value={d.reason}
                                   status={d.reason.trim() === "" ? "error" : undefined}
                                   onChange={(e) => decide(r.driverId, { reason: e.target.value })} />
                        )}
                    </Space>
                );
            } },
        { title: t("dailyPoint.state"), key: "state", render: (_, r) => r.validated
                ? <Tag color="green" title={`${r.validatedBy ?? ""}`}>{t("dailyPoint.state.done")}</Tag>
                : <Tag color="gold">{t("dailyPoint.state.pending")}</Tag> },
    ];

    const submit = async () => {
        setError(null);
        const list: PointDecision[] = Object.entries(decisions).map(([id, d]) => ({
            driverId: Number(id), situation: d.situation, reason: d.reason.trim() === "" ? null : d.reason,
        }));
        try {
            await validate.mutateAsync({ date, decisions: list });
            void message.success(t("dailyPoint.validated", pending.length, formatDate(date)));
            setConfirming(false);
        } catch (e) {
            setConfirming(false);
            setError(e instanceof ApiError && e.fieldErrors.length > 0
                ? e.fieldErrors.map((f) => t(f.messageKey, ...f.args)).join(" ") : errorMessage(e));
        }
    };

    const missingReason = pending.some((r) => decisions[r.driverId]?.situation === "EXEMPT"
        && decisions[r.driverId]!.reason.trim() === "");

    return (
        <>
            <div className="fms-toolbar">
                <Space wrap>
                    <DatePicker value={dayjs(date)} format={DATE_FORMAT} allowClear={false}
                                disabledDate={(d) => d.isAfter(dayjs(), "day")} onChange={(d) => d && setDate(d.format(API_DATE_FORMAT))} />
                    <Typography.Text type="secondary">{t("dailyPoint.hint")}</Typography.Text>
                </Space>
                {data?.canValidate && pending.length > 0 && (
                    <Button type="primary" icon={<CheckOutlined />} disabled={missingReason} onClick={() => setConfirming(true)}>
                        {t("dailyPoint.validate")}
                    </Button>
                )}
            </div>
            {data && !data.covered && <Alert type="warning" showIcon style={{ marginBottom: 12 }} title={t("dailyPoint.notCovered")} />}
            {data?.restDay && <Alert type="info" showIcon style={{ marginBottom: 12 }} title={t("dailyPoint.restDay")} />}
            {error && <Alert type="error" showIcon closable={{ onClose: () => setError(null) }} style={{ marginBottom: 12 }} title={error} />}
            {data && (
                <Kpis>
                    <Kpi label={t("dailyPoint.kpi.expected")} value={formatMoney(data.expected, data.currency)} />
                    <Kpi label={t("dailyPoint.kpi.received")} value={formatMoney(data.received, data.currency)} />
                    <Kpi label={t("dailyPoint.kpi.difference")} value={<Amount value={data.difference} currency={data.currency} signed />}
                         caption={t("dailyPoint.kpi.difference.caption")} />
                    <Kpi label={data.pending > 0 ? t("dailyPoint.kpi.pending") : t("dailyPoint.kpi.allDone")}
                         value={data.pending > 0 ? data.pending : rows.length > 0 ? "✓" : t("common.none")}
                         tone={data.pending > 0 ? "warning" : "positive"} caption={t("dailyPoint.count", rows.length)} />
                </Kpis>
            )}
            {day.error ? <Alert type="error" showIcon title={errorMessage(day.error)} /> : (
                <Table<PointRow> rowKey="driverId" size="middle" columns={columns} dataSource={rows}
                                 loading={day.isPending || day.isFetching} pagination={false} scroll={{ x: 1000 }}
                                 locale={{ emptyText: <Empty description={t("dailyPoint.empty.text")} /> }} />
            )}
            <DayEnvelopes date={date} />
            <Modal open={confirming} title={t("dailyPoint.confirm.title", formatDate(date))} okText={t("dailyPoint.validate")}
                   cancelText={t("common.cancel")} onCancel={() => setConfirming(false)} onOk={() => void submit()}
                   okButtonProps={{ loading: validate.isPending }}>
                <p>{t("dailyPoint.confirm.text", pending.length, shortages)}</p>
            </Modal>
        </>
    );
}
