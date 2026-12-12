import { useState } from "react";
import { Alert, App, Button, Empty, Form, Input, Modal, Radio, Select, Space, Table, Tabs, Tag, Tooltip, Typography,
    type TableColumnsType } from "antd";
import { MailOutlined, StopOutlined, UndoOutlined, UserAddOutlined } from "@ant-design/icons";
import { Controller, useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { useCancelInvitation, useChangeRole, useInvite, useResendInvitation, useSetMemberActive, useTeam,
    useTeamActivity } from "./api";
import { useEmployees } from "../employees/api";
import { ActivityTable } from "./Activity";
import { INVITABLE_ROLES, type Invitation, type Member, type Role } from "./types";
import { applyServerErrors } from "@/lib/forms";
import { errorMessage } from "@/lib/errors";
import { formatDate, formatDateTime } from "@/lib/format";
import { t } from "@/i18n/t";

/**
 * Team (owner only, ADR SaaS-008): members and their roles, invitations by e-mail, the security trail of everyone.
 * The plan's "users" limit counts active members and open invitations; the server enforces it.
 */
export function TeamPage() {
    const team = useTeam();
    const [inviting, setInviting] = useState(false);
    const [tab, setTab] = useState("members");
    const data = team.data;

    if (team.error) {
        return <div className="fms-panel"><Alert type="error" showIcon title={errorMessage(team.error)} /></div>;
    }

    const seats = data ? (data.seatsMax === null ? t("team.seats.unlimited", data.seatsUsed)
        : t("team.seats", data.seatsUsed, data.seatsMax)) : "";
    const invite = (
        <Button type="primary" icon={<UserAddOutlined />} disabled={!data?.canInvite} onClick={() => setInviting(true)}>
            {t("team.invite")}
        </Button>
    );

    return (
        <div className="fms-panel">
            <div className="fms-toolbar">
                <Typography.Text type="secondary">{seats}</Typography.Text>
                {data && !data.canInvite ? <Tooltip title={t("team.seats.full")}>{invite}</Tooltip> : invite}
            </div>
            <Tabs activeKey={tab} onChange={setTab} items={[
                { key: "members", label: t("team.tab.members"), children: <Members rows={data?.members ?? []} loading={team.isPending} /> },
                { key: "invitations", label: t("team.tab.invitations", data?.invitations.length ?? 0),
                    children: <Invitations rows={data?.invitations ?? []} loading={team.isPending} /> },
                { key: "activity", label: t("team.tab.activity"), children: <TeamActivity members={data?.members ?? []} /> },
            ]} />
            <InviteModal open={inviting} onClose={() => setInviting(false)} />
        </div>
    );
}

function Members({ rows, loading }: { rows: Member[]; loading: boolean }) {
    /** Members paid a salary (an employee record is linked to them): the owner reads the employees. */
    const employees = useEmployees();
    const salaried = new Set((employees.data ?? []).filter((e) => e.userId !== null && e.status === "ACTIVE").map((e) => e.userId));
    const { message, modal } = App.useApp();
    const changeRole = useChangeRole();
    const setActive = useSetMemberActive();

    const askRole = (m: Member, role: Role) => modal.confirm({
        title: t("team.role.confirm.title", m.fullName),
        content: t("team.role.confirm.text", t(`enum.Role.${m.role}`), t(`enum.Role.${role}`)),
        okText: t("team.role.change"), cancelText: t("common.cancel"),
        onOk: async () => {
            try {
                await changeRole.mutateAsync({ userId: m.userId, role });
                void message.success(t("team.role.changed", m.fullName));
            } catch (e) {
                void message.error(errorMessage(e));
            }
        },
    });

    const askActive = (m: Member, active: boolean) => modal.confirm({
        title: t(active ? "team.enable.title" : "team.disable.title", m.fullName),
        content: t(active ? "team.enable.text" : "team.disable.text"),
        okText: t(active ? "team.enable" : "team.disable"), okButtonProps: { danger: !active }, cancelText: t("common.cancel"),
        onOk: async () => {
            try {
                await setActive.mutateAsync({ userId: m.userId, active });
                void message.success(t(active ? "team.enabled" : "team.disabled", m.fullName));
            } catch (e) {
                void message.error(errorMessage(e));
            }
        },
    });

    const columns: TableColumnsType<Member> = [
        { title: t("team.member"), key: "who", render: (_, m) => (
                <Space orientation="vertical" size={0}>
                    <Typography.Text strong>
                        {m.fullName}{m.self && <Typography.Text type="secondary"> ({t("team.you")})</Typography.Text>}
                        {salaried.has(m.userId) && <Tag color="blue" style={{ marginLeft: 8 }}>{t("team.salaried")}</Tag>}
                    </Typography.Text>
                    <Typography.Text type="secondary">{m.email}</Typography.Text>
                </Space>
            ) },
        { title: t("user.role"), key: "role", width: 220, render: (_, m) => (m.role === "OWNER"
                ? t("enum.Role.OWNER")
                : <Select<Role> size="small" value={m.role} style={{ width: 200 }} disabled={m.status === "DISABLED"}
                                onChange={(role) => askRole(m, role)}
                                options={INVITABLE_ROLES.map((r) => ({ value: r, label: t(`enum.Role.${r}`) }))} />) },
        { title: t("team.status"), dataIndex: "status", render: (s: Member["status"]) => (s === "ACTIVE"
                ? <Tag color="green">{t("team.status.ACTIVE")}</Tag> : <Tag>{t("team.status.DISABLED")}</Tag>) },
        { title: t("team.lastLogin"), dataIndex: "lastLoginAt", className: "fms-nowrap", render: (v: string | null) => formatDateTime(v) },
        { title: "", key: "actions", align: "right", render: (_, m) => (m.role === "OWNER" ? null : m.status === "ACTIVE"
                ? <Button size="small" danger icon={<StopOutlined />} onClick={() => askActive(m, false)}>{t("team.disable")}</Button>
                : <Button size="small" icon={<UndoOutlined />} onClick={() => askActive(m, true)}>{t("team.enable")}</Button>) },
    ];
    return <Table<Member> rowKey="userId" size="middle" loading={loading} columns={columns} dataSource={rows}
                          pagination={false} scroll={{ x: 760 }} rowClassName={(m) => (m.status === "DISABLED" ? "fms-row-muted" : "")} />;
}

function Invitations({ rows, loading }: { rows: Invitation[]; loading: boolean }) {
    const { message, modal } = App.useApp();
    const resend = useResendInvitation();
    const cancel = useCancelInvitation();

    const doResend = async (i: Invitation) => {
        try {
            await resend.mutateAsync(i.id);
            void message.success(t("team.invitation.resent", i.email));
        } catch (e) {
            void message.error(errorMessage(e));
        }
    };
    const askCancel = (i: Invitation) => modal.confirm({
        title: t("team.invitation.cancel.title", i.email), content: t("team.invitation.cancel.text"),
        okText: t("team.invitation.cancel"), okButtonProps: { danger: true }, cancelText: t("common.back"),
        onOk: async () => {
            try {
                await cancel.mutateAsync(i.id);
                void message.success(t("team.invitation.cancelled", i.email));
            } catch (e) {
                void message.error(errorMessage(e));
            }
        },
    });

    const columns: TableColumnsType<Invitation> = [
        { title: t("team.email"), dataIndex: "email", render: (v: string) => <Typography.Text strong>{v}</Typography.Text> },
        { title: t("user.role"), dataIndex: "role", render: (r: Role) => t(`enum.Role.${r}`) },
        { title: t("team.invitedBy"), dataIndex: "invitedBy" },
        { title: t("team.sentAt"), dataIndex: "lastSentAt", className: "fms-nowrap", render: (v: string) => formatDateTime(v) },
        { title: t("team.expiresAt"), key: "exp", className: "fms-nowrap", render: (_, i) => (i.expired
                ? <Tag color="orange">{t("team.invitation.expired")}</Tag> : formatDate(i.expiresAt)) },
        { title: "", key: "actions", align: "right", className: "fms-nowrap", render: (_, i) => (
                <Space>
                    <Button size="small" icon={<MailOutlined />} loading={resend.isPending && resend.variables === i.id}
                            onClick={() => void doResend(i)}>{t("team.invitation.resend")}</Button>
                    <Button size="small" danger onClick={() => askCancel(i)}>{t("team.invitation.cancel")}</Button>
                </Space>
            ) },
    ];
    return <Table<Invitation> rowKey="id" size="middle" loading={loading} columns={columns} dataSource={rows}
                              pagination={false} scroll={{ x: 760 }} locale={{ emptyText: <Empty description={t("team.invitations.empty")} /> }} />;
}

function TeamActivity({ members }: { members: Member[] }) {
    const [userId, setUserId] = useState<number | null>(null);
    const activity = useTeamActivity(userId);
    return (
        <>
            <div className="fms-toolbar">
                <Select<number | null> value={userId} onChange={setUserId} style={{ minWidth: 240 }}
                                       options={[{ value: null, label: t("team.activity.everyone") },
                                           ...members.map((m) => ({ value: m.userId, label: m.fullName }))]} />
            </div>
            <ActivityTable rows={activity.data ?? []} loading={activity.isPending} showUser />
        </>
    );
}

const inviteSchema = z.object({
    email: z.email(t("validation.email")).trim().min(1, t("validation.required")),
    role: z.enum(INVITABLE_ROLES),
});
type InviteValues = z.infer<typeof inviteSchema>;

/** E-mail and role of the new member; the link sent is valid seven days. */
function InviteModal({ open, onClose }: { open: boolean; onClose: () => void }) {
    const { message } = App.useApp();
    const invite = useInvite();
    const [errors, setErrors] = useState<string[]>([]);
    const { control, handleSubmit, reset, setError, formState: { errors: fieldErrors, isSubmitting } } =
        useForm<InviteValues>({ resolver: zodResolver(inviteSchema), defaultValues: { email: "", role: "CASHIER" } });

    const close = () => {
        reset();
        setErrors([]);
        onClose();
    };
    const submit = handleSubmit(async (v) => {
        setErrors([]);
        try {
            await invite.mutateAsync({ email: v.email.trim(), role: v.role });
            void message.success(t("team.invitation.sent", v.email.trim()));
            close();
        } catch (e) {
            setErrors(applyServerErrors(e, setError, ["email", "role"]));
        }
    });

    return (
        <Modal open={open} title={t("team.invite.title")} okText={t("team.invite.send")} cancelText={t("common.cancel")}
               onCancel={close} onOk={() => void submit()} okButtonProps={{ loading: isSubmitting }} destroyOnHidden>
            <Typography.Paragraph type="secondary">{t("team.invite.help")}</Typography.Paragraph>
            {errors.map((m) => <Alert key={m} type="error" showIcon title={m} style={{ marginBottom: 12 }} />)}
            <Form layout="vertical" requiredMark={false} onSubmitCapture={(e) => { e.preventDefault(); void submit(); }}>
                <Form.Item label={t("team.email")} validateStatus={fieldErrors.email ? "error" : ""} help={fieldErrors.email?.message}>
                    <Controller name="email" control={control} render={({ field }) => (
                        <Input {...field} type="email" inputMode="email" autoComplete="off" autoFocus />
                    )} />
                </Form.Item>
                <Form.Item label={t("user.role")} validateStatus={fieldErrors.role ? "error" : ""} help={fieldErrors.role?.message}>
                    <Controller name="role" control={control} render={({ field }) => (
                        <Radio.Group {...field} className="fms-role-choice">
                            <Space orientation="vertical">
                                {INVITABLE_ROLES.map((r) => (
                                    <Radio key={r} value={r}>
                                        <Typography.Text strong>{t(`enum.Role.${r}`)}</Typography.Text>
                                        <br /><Typography.Text type="secondary">{t(`team.role.help.${r}`)}</Typography.Text>
                                    </Radio>
                                ))}
                            </Space>
                        </Radio.Group>
                    )} />
                </Form.Item>
            </Form>
        </Modal>
    );
}
