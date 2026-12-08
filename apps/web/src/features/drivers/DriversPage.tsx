import { useEffect, useState } from "react";
import { Alert, Button, Empty, Input, Select, Space, Table, Tabs, Tag, Typography, type TableColumnsType } from "antd";
import { PlusOutlined } from "@ant-design/icons";
import { getRouteApi } from "@tanstack/react-router";
import { useAssignments, useDrivers } from "./api.ts";
import {
    ASSIGNMENT_STATE_COLORS, DRIVER_STATUSES, DRIVER_STATUS_COLORS, type Assignment, type Driver, type DriverStatus,
} from "./types";
import { DriverFormDrawer } from "./DriverFormDrawer";
import { AssignmentDrawer } from "./AssignmentDrawer";
import { ModuleReadOnlyNotice, useModuleAccess } from "@/components/fleet/access";
import { formatDate, formatMoney } from "@/lib/format.ts";
import { errorMessage } from "@/lib/errors.ts";
import { t } from "@/i18n/t.ts";

const route = getRouteApi("/app/drivers");

/** "60 000 FCFA / mois", "30 % des versements", "50 000 FCFA + 10 %". */
function payLabel(d: Driver): string {
    const fixed = formatMoney(d.fixedSalary, d.currency);
    const rate = d.commissionRate === null ? "" : `${String(d.commissionRate).replace(".", ",")} %`;
    switch (d.payScheme) {
        case "FIXED":
            return t("driver.pay.fixed", fixed);
        case "PERCENTAGE":
            return t("driver.pay.percent", rate);
        default:
            return t("driver.pay.mixed", fixed, rate);
    }
}

const driverColumns: TableColumnsType<Driver> = [
    { title: t("driver.name"), dataIndex: "displayName", render: (v: string) => <Typography.Text strong>{v}</Typography.Text> },
    { title: t("driver.phone"), dataIndex: "phone" },
    {
        title: t("driver.status"),
        dataIndex: "status",
        render: (s: DriverStatus) => <Tag color={DRIVER_STATUS_COLORS[s]}>{t(`enum.DriverStatus.${s}`)}</Tag>,
    },
    {
        title: t("driver.vehicles"),
        key: "vehicles",
        render: (_, d) => d.vehicles.length === 0 ? <Typography.Text type="secondary">{t("driver.vehicles.none")}</Typography.Text>
            : d.vehicles.map((v) => (
                <Tag key={`${v.vehicleId}-${v.role}`}>{v.registration}{v.role !== "PRIMARY" ? ` · ${t(`enum.AssignmentRole.${v.role}`)}` : ""}</Tag>
            )),
    },
    { title: t("driver.payScheme"), key: "pay", render: (_, d) => payLabel(d) },
    { title: t("driver.hireDate"), dataIndex: "hireDate", render: (v: string | null) => formatDate(v) },
];

const assignmentColumns: TableColumnsType<Assignment> = [
    { title: t("assignment.driver"), dataIndex: "driverName", render: (v: string) => <Typography.Text strong>{v}</Typography.Text> },
    { title: t("assignment.vehicle"), dataIndex: "registration" },
    { title: t("assignment.role"), dataIndex: "role", render: (r: Assignment["role"]) => t(`enum.AssignmentRole.${r}`) },
    { title: t("assignment.startDate"), dataIndex: "startDate", render: (v: string) => formatDate(v) },
    {
        title: t("assignment.endDate"),
        dataIndex: "endDate",
        render: (v: string | null) => (v ? formatDate(v) : t("assignment.endDate.none")),
    },
    {
        title: t("assignment.expectedDaily.short"),
        dataIndex: "expectedDaily",
        align: "right",
        render: (v: number | null, a) => formatMoney(v, a.currency),
    },
    {
        title: t("common.status"),
        dataIndex: "state",
        render: (s: Assignment["state"]) => <Tag color={ASSIGNMENT_STATE_COLORS[s]}>{t(`assignment.state.${s}`.toLowerCase())}</Tag>,
    },
];

type Editing<T> = { mode: "closed" } | { mode: "create" } | { mode: "edit"; item: T };

/** Drivers module: the drivers and their assignments (desktop DriversModuleScreen). */
export function DriversPage() {
    const search = route.useSearch();
    const navigate = route.useNavigate();
    const { editable } = useModuleAccess();
    const [text, setText] = useState(search.q ?? "");
    const [driver, setDriver] = useState<Editing<Driver>>({ mode: "closed" });
    const [assignment, setAssignment] = useState<Editing<Assignment>>({ mode: "closed" });
    const drivers = useDrivers({ q: search.q, status: search.status });
    const assignments = useAssignments({}, search.tab === "assignments");

    useEffect(() => {
        const handle = window.setTimeout(() => {
            const q = text.trim() || undefined;
            if (q !== search.q) {
                void navigate({ to: "/drivers", search: { ...search, q }, replace: true });
            }
        }, 300);
        return () => window.clearTimeout(handle);
    }, [text, search, navigate]);

    const driversTab = (
        <>
            <div className="fms-toolbar">
                <Space wrap>
                    <Input.Search allowClear placeholder={t("common.search")} value={text} onChange={(e) => setText(e.target.value)}
                                  style={{ width: 260 }} />
                    <Select<DriverStatus | undefined>
                        allowClear
                        placeholder={t("common.allStatuses")}
                        value={search.status}
                        onChange={(status) => void navigate({ to: "/drivers", search: { ...search, status } })}
                        options={DRIVER_STATUSES.map((s) => ({ value: s, label: t(`enum.DriverStatus.${s}`) }))}
                        style={{ width: 180 }}
                    />
                    {drivers.data && <Typography.Text type="secondary">{t("driver.count", drivers.data.length)}</Typography.Text>}
                </Space>
                {editable && (
                    <Button type="primary" icon={<PlusOutlined />} onClick={() => setDriver({ mode: "create" })}>
                        {t("driver.create")}
                    </Button>
                )}
            </div>
            {drivers.error ? (
                <Alert type="error" showIcon title={errorMessage(drivers.error)}
                       action={<Button onClick={() => void drivers.refetch()}>{t("common.retry")}</Button>} />
            ) : (
                <Table<Driver>
                    rowKey="id"
                    size="middle"
                    columns={driverColumns}
                    dataSource={drivers.data ?? []}
                    loading={drivers.isPending || drivers.isFetching}
                    pagination={{ pageSize: 50, hideOnSinglePage: true }}
                    scroll={{ x: 900 }}
                    onRow={(item) => ({ onClick: () => setDriver({ mode: "edit", item }), style: { cursor: "pointer" } })}
                    locale={{ emptyText: <Empty description={search.q || search.status ? t("common.noResultText") : t("driver.empty")} /> }}
                />
            )}
        </>
    );

    const assignmentsTab = (
        <>
            <div className="fms-toolbar">
                <Typography.Text type="secondary">{t("assignment.hint")}</Typography.Text>
                {editable && (
                    <Button type="primary" icon={<PlusOutlined />} onClick={() => setAssignment({ mode: "create" })}>
                        {t("assignment.create")}
                    </Button>
                )}
            </div>
            {assignments.error ? (
                <Alert type="error" showIcon title={errorMessage(assignments.error)} />
            ) : (
                <Table<Assignment>
                    rowKey="id"
                    size="middle"
                    columns={assignmentColumns}
                    dataSource={assignments.data ?? []}
                    loading={assignments.isPending || assignments.isFetching}
                    pagination={{ pageSize: 50, hideOnSinglePage: true }}
                    scroll={{ x: 900 }}
                    onRow={(item) => ({ onClick: () => setAssignment({ mode: "edit", item }), style: { cursor: "pointer" } })}
                    locale={{ emptyText: <Empty description={t("assignment.empty")} /> }}
                />
            )}
        </>
    );

    return (
        <div className="fms-panel">
            <ModuleReadOnlyNotice />
            <Tabs
                activeKey={search.tab ?? "drivers"}
                onChange={(tab) => void navigate({ to: "/drivers", search: { ...search, tab: tab === "drivers" ? undefined : "assignments" } })}
                items={[
                    { key: "drivers", label: t("driver.tab.drivers"), children: driversTab },
                    { key: "assignments", label: t("driver.tab.assignments"), children: assignmentsTab },
                ]}
            />
            <DriverFormDrawer
                open={driver.mode !== "closed"}
                driver={driver.mode === "edit" ? driver.item : null}
                onClose={() => setDriver({ mode: "closed" })}
            />
            <AssignmentDrawer
                open={assignment.mode !== "closed"}
                assignment={assignment.mode === "edit" ? assignment.item : null}
                onClose={() => setAssignment({ mode: "closed" })}
            />
        </div>
    );
}
