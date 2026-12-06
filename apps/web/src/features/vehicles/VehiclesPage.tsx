import { useEffect, useState } from "react";
import { Alert, Button, Empty, Input, Select, Space, Table, Tag, Typography, type TableColumnsType } from "antd";
import { PlusOutlined } from "@ant-design/icons";
import { getRouteApi } from "@tanstack/react-router";
import { useVehicles } from "./api.ts";
import { STATUS_COLORS, VEHICLE_STATUSES, type Vehicle, type VehicleStatus } from "./types.ts";
import { VehicleFormDrawer } from "./VehicleFormDrawer";
import { formatDate, formatInteger, formatMoney } from "@/lib/format";
import { errorMessage } from "@/lib/errors";
import { t } from "@/i18n/t";

const route = getRouteApi("/app/vehicles");

const columns: TableColumnsType<Vehicle> = [
    {
        title: t("vehicle.registration"),
        dataIndex: "registration",
        render: (value: string) => <Typography.Text strong>{value}</Typography.Text>,
    },
    {
        title: t("vehicle.makeModel"),
        key: "makeModel",
        render: (_, v) => `${v.make} ${v.model}`,
    },
    { title: t("vehicle.category"), dataIndex: "categoryName", render: (v: string | null) => v ?? t("common.none") },
    {
        title: t("vehicle.status"),
        dataIndex: "status",
        render: (status: VehicleStatus) => <Tag color={STATUS_COLORS[status]}>{t(`enum.VehicleStatus.${status}`)}</Tag>,
    },
    { title: t("vehicle.serviceDate.short"), dataIndex: "serviceDate", render: (v: string) => formatDate(v) },
    {
        title: t("vehicle.currentMileage"),
        dataIndex: "currentMileage",
        align: "right",
        render: (v: number | null) => (v === null ? t("common.none") : `${formatInteger(v)} km`),
    },
    {
        title: t("vehicle.purchasePrice"),
        dataIndex: "purchasePrice",
        align: "right",
        render: (v: number | null, row) => formatMoney(v, row.currency),
    },
];

/** Drawer state: closed, creating, or editing a given vehicle. */
type Editing = { mode: "closed" } | { mode: "create" } | { mode: "edit"; vehicle: Vehicle };

export function VehiclesPage() {
    const search = route.useSearch();
    const navigate = route.useNavigate();
    const [text, setText] = useState(search.q ?? "");
    const [editing, setEditing] = useState<Editing>({ mode: "closed" });
    const { data, isPending, isFetching, error, refetch } = useVehicles({ q: search.q, status: search.status });

    // Text search goes to the URL (shareable, survives reload) after a short pause in typing.
    useEffect(() => {
        const handle = window.setTimeout(() => {
            const q = text.trim() || undefined;
            if (q !== search.q) {
                void navigate({ to: "/vehicles", search: { ...search, q }, replace: true });
            }
        }, 300);
        return () => window.clearTimeout(handle);
    }, [text, search, navigate]);

    return (
        <div className="fms-panel">
            <div className="fms-toolbar">
                <Space wrap>
                    <Input.Search
                        allowClear
                        placeholder={t("common.search")}
                        value={text}
                        onChange={(e) => setText(e.target.value)}
                        style={{ width: 260 }}
                    />
                    <Select<VehicleStatus | undefined>
                        allowClear
                        placeholder={t("common.allStatuses")}
                        value={search.status}
                        onChange={(status) => void navigate({ to: "/vehicles", search: { ...search, status } })}
                        options={VEHICLE_STATUSES.map((s) => ({ value: s, label: t(`enum.VehicleStatus.${s}`) }))}
                        style={{ width: 200 }}
                    />
                    {data && <Typography.Text type="secondary">{t("vehicle.count", data.length)}</Typography.Text>}
                </Space>
                <Button type="primary" icon={<PlusOutlined />} onClick={() => setEditing({ mode: "create" })}>
                    {t("vehicle.create")}
                </Button>
            </div>

            {error ? (
                <Alert
                    type="error"
                    showIcon
                    title={errorMessage(error)}
                    action={<Button onClick={() => void refetch()}>{t("common.retry")}</Button>}
                />
            ) : (
                <Table<Vehicle>
                    rowKey="id"
                    size="middle"
                    columns={columns}
                    dataSource={data ?? []}
                    loading={isPending || isFetching}
                    pagination={{ pageSize: 50, hideOnSinglePage: true }}
                    scroll={{ x: 900 }}
                    onRow={(vehicle) => ({ onClick: () => setEditing({ mode: "edit", vehicle }), style: { cursor: "pointer" } })}
                    locale={{
                        emptyText: <Empty description={search.q || search.status ? t("common.noResultText") : t("common.none")} />,
                    }}
                />
            )}

            <VehicleFormDrawer
                open={editing.mode !== "closed"}
                vehicle={editing.mode === "edit" ? editing.vehicle : null}
                onClose={() => setEditing({ mode: "closed" })}
            />
        </div>
    );
}
