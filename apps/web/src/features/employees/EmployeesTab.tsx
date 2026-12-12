import { useEffect, useState } from "react";
import { Button, Empty, Space, Table, Tag, Typography, type TableColumnsType } from "antd";
import { PlusOutlined } from "@ant-design/icons";
import { useEmployees } from "./api.ts";
import type { Employee } from "./types";
import { EmployeeDrawer, type SelfPreset } from "./EmployeeDrawer";
import { useModuleAccess } from "@/components/fleet/access";
import { useProfile } from "../profile/api";
import { errorMessage } from "@/lib/errors";
import { formatDate, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

interface Props {
    /** Opened from the profile ("I am also paid"): a new record for oneself. */
    self?: boolean;
    onSelfDone?: () => void;
}

/**
 * Employees other than drivers, paid a monthly salary with the same contributions and ITS as the drivers. Their
 * payslips are prepared with the drivers' (Payslips tab). Basic: no feature needed.
 */
export function EmployeesTab({ self = false, onSelfDone }: Props) {
    const access = useModuleAccess("PAYROLL");
    const employees = useEmployees();
    const profile = useProfile();
    const [open, setOpen] = useState<{ employee: Employee | null; preset: SelfPreset | null } | null>(null);

    const mine = employees.data?.find((e) => e.self) ?? null;
    useEffect(() => {
        if (self && employees.data && profile.data && access.editable && open === null) {
            setOpen(mine ? { employee: mine, preset: null }
                : { employee: null, preset: { userId: profile.data.userId, fullName: profile.data.fullName } });
            onSelfDone?.();
        }
    }, [self, employees.data, profile.data, access.editable]);

    const columns: TableColumnsType<Employee> = [
        { title: t("employee.name"), key: "name", render: (_, e) => (
                <Space size={0} orientation="vertical">
                    <Typography.Text strong>{e.displayName}</Typography.Text>
                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>{e.jobTitle}</Typography.Text>
                </Space>
            ) },
        { title: t("employee.user"), key: "user", responsive: ["md"], render: (_, e) => (e.userId === null
                ? <Typography.Text type="secondary">{t("employee.user.none")}</Typography.Text>
                : <Space size={4}>{e.userName}<Tag>{t(`enum.Role.${e.userRole}`)}</Tag>{e.self && <Tag color="blue">{t("employee.user.you")}</Tag>}</Space>) },
        { title: t("driver.hireDate"), key: "hire", responsive: ["lg"], render: (_, e) => formatDate(e.hireDate) },
        { title: t("employee.monthlySalary"), key: "salary", align: "right", render: (_, e) => formatMoney(e.monthlySalary, e.currency) },
        { title: t("employee.charges"), key: "charges", responsive: ["lg"], render: (_, e) => (
                <Space size={4}>
                    {e.cnssSubject && <Tag>CNSS</Tag>}
                    {e.itsSubject && <Tag>ITS</Tag>}
                    {!e.cnssSubject && !e.itsSubject && <Typography.Text type="secondary">—</Typography.Text>}
                </Space>
            ) },
        { title: t("driver.status"), key: "status", render: (_, e) => (
                <Tag color={e.status === "ACTIVE" ? "green" : undefined}>{t(`enum.EmployeeStatus.${e.status}`)}</Tag>
            ) },
    ];

    return (
        <>
            <div className="fms-toolbar">
                <Typography.Text type="secondary">{t("employee.tab.intro")}</Typography.Text>
                {access.editable && (
                    <Space wrap>
                        {profile.data && !mine && (
                            <Button onClick={() => setOpen({ employee: null, preset: { userId: profile.data.userId, fullName: profile.data.fullName } })}>
                                {t("employee.addSelf")}
                            </Button>
                        )}
                        <Button type="primary" icon={<PlusOutlined />} onClick={() => setOpen({ employee: null, preset: null })}>
                            {t("employee.create")}
                        </Button>
                    </Space>
                )}
            </div>
            {employees.error ? <Typography.Text type="danger">{errorMessage(employees.error)}</Typography.Text> : (
                <Table<Employee> rowKey="id" size="middle" columns={columns} dataSource={employees.data ?? []}
                                 loading={employees.isPending} pagination={false}
                                 rowClassName={(e) => (e.status === "INACTIVE" ? "fms-row-muted" : "")}
                                 onRow={(e) => ({ onClick: () => setOpen({ employee: e, preset: null }), style: { cursor: "pointer" } })}
                                 locale={{ emptyText: <Empty description={<>
                                         <Typography.Text strong>{t("employee.empty.title")}</Typography.Text><br />{t("employee.empty.text")}
                                     </>} /> }} />
            )}
            <EmployeeDrawer open={open !== null} employee={open?.employee ?? null} preset={open?.preset ?? null}
                            onClose={() => setOpen(null)} />
        </>
    );
}
