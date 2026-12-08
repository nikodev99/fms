import { useState } from "react";
import { Alert, Button, Empty, Select, Space, Table, Tabs, Tag, Typography, type TableColumnsType } from "antd";
import { PlusOutlined } from "@ant-design/icons";
import dayjs from "dayjs";
import { getRouteApi } from "@tanstack/react-router";
import { useCollections } from "./api.ts";
import type { Collection } from "./types";
import { CollectionDrawer } from "./CollectionDrawer";
import { CalendarTab } from "./CalendarTab";
import { DriverAccountsTab } from "./DriverAccountsTab";
import { useDrivers } from "../drivers/api";
import { Kpi, Kpis } from "@/components/finance/Kpi";
import { Amount } from "@/components/finance/Amount";
import { PeriodPicker, todayOnly, type PeriodValue } from "@/components/finance/PeriodPicker";
import { ModuleReadOnlyNotice, useModuleAccess } from "@/components/fleet/access";
import { errorMessage } from "@/lib/errors";
import { formatDate, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

const route = getRouteApi("/app/collections");

type Editing = { mode: "closed" } | { mode: "create" } | { mode: "edit"; item: Collection };

/** Operations › Collections: collections received, calendar, driver accounts (desktop CollectionsModuleScreen). */
export function CollectionsPage() {
    const search = route.useSearch();
    const navigate = route.useNavigate();
    const tab = search.tab ?? "list";
    const { editable } = useModuleAccess("CASH");
    const [period, setPeriod] = useState<PeriodValue>(todayOnly());
    const [driverId, setDriverId] = useState<number | undefined>();
    const collections = useCollections(period.from, period.to, driverId);
    const drivers = useDrivers({});
    const [editing, setEditing] = useState<Editing>({ mode: "closed" });
    const data = collections.data;

    const columns: TableColumnsType<Collection> = [
        { title: t("collection.date"), key: "date", width: 130, render: (_, c) => (
                <Space orientation="vertical" size={0}>
                    <span>{formatDate(c.date)}</span>
                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>{dayjs(c.recordedAt).format("HH:mm")}</Typography.Text>
                </Space>
            ) },
        { title: t("collection.driver"), dataIndex: "driverName", render: (v: string) => <Typography.Text strong>{v}</Typography.Text> },
        { title: t("collection.vehicle"), dataIndex: "registration" },
        { title: t("collection.account"), dataIndex: "accountName" },
        { title: t("collection.amount"), key: "amount", align: "right", render: (_, c) => (
                <Amount value={c.kind === "CREDIT_NOTE" ? -c.amount : c.amount} currency={c.currency} signed={c.kind === "CREDIT_NOTE"}
                        strike={c.status === "CREDITED"} />
            ) },
        { title: t("collection.kind"), key: "kind", render: (_, c) => c.kind === "CREDIT_NOTE"
                ? <Tag color="purple" title={c.reason ?? undefined}>{t("enum.CollectionKind.CREDIT_NOTE")}</Tag>
                : c.status === "CREDITED" ? <Tag>{t("enum.CollectionStatus.CREDITED")}</Tag>
                    : <Tag color="green">{t("enum.CollectionKind.COLLECTION")}</Tag> },
        { title: t("collection.cashier"), dataIndex: "cashier" },
    ];

    const items = [
        {
            key: "list",
            label: t("collections.tab.list"),
            children: (
                <>
                    {data && (
                        <Kpis>
                            <Kpi label={t("collections.kpi.period")} value={formatMoney(data.received, data.currency)}
                                 caption={t("collections.kpi.today.caption", data.entries)} tone="positive" />
                        </Kpis>
                    )}
                    <div className="fms-toolbar">
                        <Space wrap>
                            <PeriodPicker value={period} onChange={setPeriod} />
                            <Select allowClear showSearch optionFilterProp="label" placeholder={t("collections.filter.allDrivers")}
                                    style={{ minWidth: 220 }} value={driverId} onChange={setDriverId}
                                    options={(drivers.data ?? []).map((d) => ({ value: d.id, label: `${d.lastName} ${d.firstName}` }))} />
                            <Typography.Text type="secondary">{t("collections.count", data?.entries ?? 0)}</Typography.Text>
                        </Space>
                        {editable && (
                            <Button type="primary" icon={<PlusOutlined />} onClick={() => setEditing({ mode: "create" })}>{t("collection.create")}</Button>
                        )}
                    </div>
                    {collections.error ? <Alert type="error" showIcon title={errorMessage(collections.error)} /> : (
                        <Table<Collection> rowKey="id" size="middle" columns={columns} dataSource={data?.rows ?? []}
                                           loading={collections.isPending || collections.isFetching} pagination={{ pageSize: 50, hideOnSinglePage: true }}
                                           scroll={{ x: 900 }} rowClassName={(c) => (c.status === "CREDITED" ? "fms-row-muted" : "")}
                                           onRow={(item) => ({ onClick: () => setEditing({ mode: "edit", item }), style: { cursor: "pointer" } })}
                                           locale={{ emptyText: <Empty description={t("collections.empty.text")} /> }} />
                    )}
                </>
            ),
        },
        { key: "calendar", label: t("collections.tab.calendar"), children: <CalendarTab /> },
        { key: "accounts", label: t("collections.tab.accounts"), children: <DriverAccountsTab /> },
    ];

    return (
        <div className="fms-panel">
            <ModuleReadOnlyNotice area="CASH" />
            <Tabs activeKey={tab} items={items} destroyOnHidden
                  onChange={(k) => void navigate({ to: "/collections", search: { tab: k === "list" ? undefined : (k as "calendar" | "accounts") } })} />
            <CollectionDrawer open={editing.mode !== "closed"} collection={editing.mode === "edit" ? editing.item : null}
                              onClose={() => setEditing({ mode: "closed" })} />
        </div>
    );
}
