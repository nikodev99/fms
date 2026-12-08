import { useState } from "react";
import { Alert, Button, Empty, Progress, Space, Switch, Table, Tabs, Tag, Typography, type TableColumnsType } from "antd";
import { PlusOutlined } from "@ant-design/icons";
import { getRouteApi } from "@tanstack/react-router";
import { useEvents, usePlans, useRepairs } from "./api.ts";
import { DUE_COLORS, LEVEL_COLORS, type DueStatus, type MaintenanceEvent, type MaintenancePlan, type RepairRow } from "./types";
import { PlanDrawer } from "./PlanDrawer";
import { EventDrawer } from "./EventDrawer";
import { ModuleReadOnlyNotice, useModuleAccess } from "@/components/fleet/access";
import { PlanLock } from "../settings/access";
import { formatDate, formatInteger, formatMoney } from "@/lib/format";
import { errorMessage } from "@/lib/errors";
import { t } from "@/i18n/t";

const route = getRouteApi("/app/maintenance");

function every(p: MaintenancePlan): string {
    const parts: string[] = [];
    if (p.intervalDays !== null) parts.push(t("plan.every.days", p.intervalDays));
    if (p.intervalKm !== null) parts.push(t("plan.every.km", formatInteger(p.intervalKm)));
    return parts.join(" / ");
}

function due(p: MaintenancePlan): string {
    const parts: string[] = [];
    if (p.nextDueDate) parts.push(formatDate(p.nextDueDate));
    if (p.nextDueKm !== null) parts.push(`${formatInteger(p.nextDueKm)} km`);
    return parts.length ? parts.join(" / ") : t("common.none");
}

const planColumns: TableColumnsType<MaintenancePlan> = [
    { title: t("plan.vehicle"), dataIndex: "registration", render: (v: string) => <Typography.Text strong>{v}</Typography.Text> },
    { title: t("plan.type"), dataIndex: "typeName" },
    { title: t("plan.interval"), key: "every", render: (_, p) => every(p) },
    {
        title: t("plan.lastDone"),
        key: "done",
        render: (_, p) => p.doneDate ? `${formatDate(p.doneDate)}${p.doneKm !== null ? ` · ${formatInteger(p.doneKm)} km` : ""}` : t("plan.never"),
    },
    { title: t("plan.nextDue"), key: "due", render: (_, p) => due(p) },
    {
        title: t("plan.status"),
        dataIndex: "status",
        render: (s: DueStatus) => <Tag color={DUE_COLORS[s]}>{t(`enum.DueStatus.${s}`)}</Tag>,
    },
];

const eventColumns: TableColumnsType<MaintenanceEvent> = [
    { title: t("event.date"), dataIndex: "date", render: (v: string) => formatDate(v) },
    { title: t("event.vehicle"), dataIndex: "registration", render: (v: string) => <Typography.Text strong>{v}</Typography.Text> },
    { title: t("event.type"), dataIndex: "typeName" },
    { title: t("event.kind"), dataIndex: "kind", render: (k: MaintenanceEvent["kind"]) => t(`enum.MaintenanceKind.${k}`) },
    { title: t("event.supplier.short"), dataIndex: "supplier", render: (v: string | null) => v ?? t("common.none") },
    {
        title: t("event.mileage.short"),
        dataIndex: "mileage",
        align: "right",
        render: (v: number | null) => (v === null ? t("common.none") : formatInteger(v)),
    },
    {
        title: t("event.cost"),
        dataIndex: "cost",
        align: "right",
        render: (v: number, e) => (
            <Typography.Text delete={e.status === "CANCELLED"}>{formatMoney(v, e.currency)}</Typography.Text>
        ),
    },
    {
        title: t("event.status"),
        dataIndex: "status",
        render: (s: MaintenanceEvent["status"]) => (
            <Tag color={s === "CANCELLED" ? "default" : "green"}>{t(`enum.MaintenanceEventStatus.${s}`)}</Tag>
        ),
    },
    {
        title: t("payment.column"),
        key: "payment",
        render: (_, e) => e.status === "CANCELLED" ? null : e.remaining > 0
            ? <Tag color={e.paid > 0 ? "gold" : "red"}>{t("payment.remaining", formatMoney(e.remaining, e.currency))}</Tag>
            : <Tag color="green">{t("payment.done")}</Tag>,
    },
];

function repairColumns(entitled: boolean): TableColumnsType<RepairRow> {
    return [
        { title: t("plan.vehicle"), dataIndex: "registration", render: (v: string) => <Typography.Text strong>{v}</Typography.Text> },
        { title: t("repair.count"), dataIndex: "repairs", align: "right" },
        { title: t("repair.total"), dataIndex: "total", align: "right", render: (v: number, r) => formatMoney(v, r.currency) },
        {
            title: t("vehicle.purchasePrice"),
            dataIndex: "purchasePrice",
            align: "right",
            render: (v: number | null, r) => formatMoney(v, r.currency),
        },
        {
            title: <span className="fms-field-label">{t("repair.threshold")}<PlanLock feature="repair_threshold" /></span>,
            key: "threshold",
            render: (_, r) => !entitled ? <Typography.Text type="secondary">{t("repair.locked")}</Typography.Text>
                : r.threshold === null ? t("enum.Level.NO_THRESHOLD")
                    : (
                        <Space orientation="vertical" size={0} style={{ minWidth: 180 }}>
                            <Progress percent={Math.min(r.usedPercent ?? 0, 100)} size="small"
                                      status={r.level === "REACHED" ? "exception" : r.level === "APPROACHING" ? "active" : "normal"} />
                            <Typography.Text type="secondary">{formatMoney(r.threshold, r.currency)}</Typography.Text>
                        </Space>
                    ),
        },
        {
            title: t("repair.level"),
            dataIndex: "level",
            render: (l: RepairRow["level"]) => (l ? <Tag color={LEVEL_COLORS[l]}>{t(`enum.Level.${l}`)}</Tag> : t("common.none")),
        },
    ];
}

type Editing<T> = { mode: "closed" } | { mode: "create" } | { mode: "edit"; item: T };

/** Maintenance module: plans and due dates, interventions, accumulated repairs (desktop MaintenanceModuleScreen). */
export function MaintenancePage() {
    const search = route.useSearch();
    const navigate = route.useNavigate();
    const { editable } = useModuleAccess();
    const tab = search.tab ?? "plans";
    const [attention, setAttention] = useState(false);
    const [plan, setPlan] = useState<Editing<MaintenancePlan>>({ mode: "closed" });
    const [event, setEvent] = useState<Editing<MaintenanceEvent>>({ mode: "closed" });
    const plans = usePlans();
    const events = useEvents();
    const repairs = useRepairs(tab === "repairs");
    const shownPlans = (plans.data ?? []).filter((p) => !attention || p.status === "OVERDUE" || p.status === "DUE_SOON");
    const entitled = repairs.data?.[0]?.thresholdEntitled ?? false;

    const failure = (error: unknown, retry: () => void) => (
        <Alert type="error" showIcon title={errorMessage(error)} action={<Button onClick={retry}>{t("common.retry")}</Button>} />
    );

    const items = [
        {
            key: "plans",
            label: t("maintenance.tab.plans"),
            children: (
                <>
                    <div className="fms-toolbar">
                        <Space wrap>
                            <Space size={6}>
                                <Switch size="small" checked={attention} onChange={setAttention} id="attention" />
                                <label htmlFor="attention">{t("plans.filter.attention")}</label>
                            </Space>
                            <Typography.Text type="secondary">{t("plans.hint")}</Typography.Text>
                        </Space>
                        {editable && (
                            <Button type="primary" icon={<PlusOutlined />} onClick={() => setPlan({ mode: "create" })}>{t("plan.create")}</Button>
                        )}
                    </div>
                    {plans.error ? failure(plans.error, () => void plans.refetch()) : (
                        <Table<MaintenancePlan> rowKey="id" size="middle" columns={planColumns} dataSource={shownPlans}
                                                loading={plans.isPending || plans.isFetching} pagination={{ pageSize: 50, hideOnSinglePage: true }}
                                                scroll={{ x: 900 }} rowClassName={(p) => (p.active ? "" : "fms-row-muted")}
                                                onRow={(item) => ({ onClick: () => setPlan({ mode: "edit", item }), style: { cursor: "pointer" } })}
                                                locale={{ emptyText: <Empty description={t("plans.empty.text")} /> }} />
                    )}
                </>
            ),
        },
        {
            key: "events",
            label: t("maintenance.tab.events"),
            children: (
                <>
                    <div className="fms-toolbar">
                        <Typography.Text type="secondary">{t("events.hint")}</Typography.Text>
                        {editable && (
                            <Button type="primary" icon={<PlusOutlined />} onClick={() => setEvent({ mode: "create" })}>{t("event.create")}</Button>
                        )}
                    </div>
                    {events.error ? failure(events.error, () => void events.refetch()) : (
                        <Table<MaintenanceEvent> rowKey="id" size="middle" columns={eventColumns} dataSource={events.data ?? []}
                                                 loading={events.isPending || events.isFetching} pagination={{ pageSize: 50, hideOnSinglePage: true }}
                                                 scroll={{ x: 900 }} rowClassName={(e) => (e.status === "CANCELLED" ? "fms-row-muted" : "")}
                                                 onRow={(item) => ({ onClick: () => setEvent({ mode: "edit", item }), style: { cursor: "pointer" } })}
                                                 locale={{ emptyText: <Empty description={t("events.empty.text")} /> }} />
                    )}
                </>
            ),
        },
        {
            key: "repairs",
            label: t("maintenance.tab.thresholds"),
            children: (
                <>
                    <Typography.Paragraph type="secondary">{t("repair.hint")}</Typography.Paragraph>
                    {repairs.error ? failure(repairs.error, () => void repairs.refetch()) : (
                        <Table<RepairRow> rowKey="vehicleId" size="middle" columns={repairColumns(entitled)}
                                          dataSource={repairs.data ?? []} loading={repairs.isPending || repairs.isFetching}
                                          pagination={{ pageSize: 50, hideOnSinglePage: true }} scroll={{ x: 900 }} />
                    )}
                </>
            ),
        },
    ];

    return (
        <div className="fms-panel">
            <ModuleReadOnlyNotice />
            <Tabs
                activeKey={tab}
                onChange={(k) => void navigate({ to: "/maintenance", search: { tab: k === "plans" ? undefined : (k as "events" | "repairs") } })}
                items={items}
            />
            <PlanDrawer open={plan.mode !== "closed"} plan={plan.mode === "edit" ? plan.item : null}
                        onClose={() => setPlan({ mode: "closed" })} />
            <EventDrawer open={event.mode !== "closed"} event={event.mode === "edit" ? event.item : null}
                         onClose={() => setEvent({ mode: "closed" })} />
        </div>
    );
}
