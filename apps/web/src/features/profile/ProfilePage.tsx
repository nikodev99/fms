import { useEffect, useState, type ReactNode } from "react";
import { Alert, App, Button, Card, Form, Input, Skeleton, Space, Table, Tag, Typography } from "antd";
import { LaptopOutlined, LogoutOutlined, MobileOutlined } from "@ant-design/icons";
import { Controller, useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { useCancelEmailChange, useChangePassword, useProfile, useProfileActivity, useRequestEmailChange, useSessions,
    useSignOutOthers, useSignOutSession, useUpdateProfile, type DeviceSession, type Profile } from "./api";
import { ActivityTable } from "../team/Activity";
import { Link } from "@tanstack/react-router";
import { updateMe, useSession } from "@/lib/session";
import { applyServerErrors } from "@/lib/forms";
import { errorMessage } from "@/lib/errors";
import { formatDateTime } from "@/lib/format";
import { t } from "@/i18n/t";

const required = t("validation.required");

function Errors({ list }: { list: string[] }) {
    return <>{list.map((m) => <Alert key={m} type="error" showIcon title={m} style={{ marginBottom: 12 }} />)}</>;
}

function Section({ title, children, extra }: { title: string; children: ReactNode; extra?: ReactNode }) {
    return <Card size="small" title={title} extra={extra} className="fms-profile-card">{children}</Card>;
}

/**
 * Profile of the signed-in member (ADR SaaS-008): name and phone, e-mail address (changed once the link sent to the
 * new address is opened), password (the other devices are signed out), the devices signed in, his own activity.
 */
export function ProfilePage() {
    const profile = useProfile();
    if (profile.error) {
        return <div className="fms-panel"><Alert type="error" showIcon title={errorMessage(profile.error)} /></div>;
    }
    if (!profile.data) {
        return <div className="fms-panel"><Skeleton active /></div>;
    }
    return (
        <div className="fms-panel">
            <div className="fms-profile-grid">
                <IdentityCard profile={profile.data} />
                <EmailCard profile={profile.data} />
                <PasswordCard />
            </div>
            <DevicesCard />
            <Section title={t("profile.activity")}>
                <OwnActivity />
            </Section>
        </div>
    );
}

const identitySchema = z.object({ fullName: z.string().trim().min(1, required), phone: z.string().trim().min(1, required) });

function IdentityCard({ profile }: { profile: Profile }) {
    const { message } = App.useApp();
    const { me } = useSession();
    const update = useUpdateProfile();
    const [errors, setErrors] = useState<string[]>([]);
    const { control, handleSubmit, reset, setError, formState: { errors: fe, isSubmitting, isDirty } } =
        useForm<z.infer<typeof identitySchema>>({ resolver: zodResolver(identitySchema),
            defaultValues: { fullName: profile.fullName, phone: profile.phone ?? "" } });
    useEffect(() => reset({ fullName: profile.fullName, phone: profile.phone ?? "" }), [profile.fullName, profile.phone, reset]);

    const submit = handleSubmit(async (v) => {
        setErrors([]);
        try {
            const saved = await update.mutateAsync({ fullName: v.fullName.trim(), phone: v.phone.trim() });
            if (me) updateMe({ ...me, fullName: saved.fullName, phone: saved.phone });
            void message.success(t("profile.identity.saved"));
        } catch (e) {
            setErrors(applyServerErrors(e, setError, ["fullName", "phone"]));
        }
    });

    return (
        <Section title={t("profile.identity")}>
            <Errors list={errors} />
            <Form layout="vertical" requiredMark={false} onSubmitCapture={(e) => { e.preventDefault(); void submit(); }}>
                <Form.Item label={t("auth.signup.fullName")} validateStatus={fe.fullName ? "error" : ""} help={fe.fullName?.message}>
                    <Controller name="fullName" control={control} render={({ field }) => <Input {...field} maxLength={60} autoComplete="name" />} />
                </Form.Item>
                <Form.Item label={t("auth.signup.phone")} validateStatus={fe.phone ? "error" : ""} help={fe.phone?.message}>
                    <Controller name="phone" control={control} render={({ field }) => (
                        <Input {...field} type="tel" inputMode="tel" maxLength={20} autoComplete="tel" />
                    )} />
                </Form.Item>
                <Form.Item label={t("user.role")}>
                    <Typography.Text>{t(`enum.Role.${profile.role}`)}</Typography.Text>
                </Form.Item>
                <Form.Item label={t("profile.salaried")}>
                    <SalariedLine profile={profile} />
                </Form.Item>
                <Button type="primary" htmlType="submit" loading={isSubmitting} disabled={!isDirty}>{t("common.save")}</Button>
            </Form>
        </Section>
    );
}

/**
 * Whether he is also paid a salary: the owner and the accountant (the payroll roles) open or create their own
 * employee record from here; the others only see whether they have one.
 */
function SalariedLine({ profile }: { profile: Profile }) {
    const payroll = profile.role === "OWNER" || profile.role === "ACCOUNTANT";
    return (
        <Space wrap size={8}>
            {profile.salaried ? <Tag color="blue">{t("profile.salaried.yes")}</Tag>
                : <Typography.Text type="secondary">{t("profile.salaried.no")}</Typography.Text>}
            {payroll && (
                <Link to="/payroll" search={{ tab: "employees", self: true }}>
                    {profile.salaried ? t("profile.salaried.open") : t("profile.salaried.declare")}
                </Link>
            )}
        </Space>
    );
}

const emailSchema = z.object({
    email: z.email(t("validation.email")).trim().min(1, required),
    password: z.string().min(1, required),
});

function EmailCard({ profile }: { profile: Profile }) {
    const { message } = App.useApp();
    const request = useRequestEmailChange();
    const cancel = useCancelEmailChange();
    const [errors, setErrors] = useState<string[]>([]);
    const { control, handleSubmit, reset, setError, formState: { errors: fe, isSubmitting } } =
        useForm<z.infer<typeof emailSchema>>({ resolver: zodResolver(emailSchema), defaultValues: { email: "", password: "" } });

    const submit = handleSubmit(async (v) => {
        setErrors([]);
        try {
            await request.mutateAsync({ email: v.email.trim(), password: v.password });
            reset();
            void message.success(t("profile.email.sent", v.email.trim()));
        } catch (e) {
            setErrors(applyServerErrors(e, setError, ["email", "password"]));
        }
    });

    const doCancel = async () => {
        try {
            await cancel.mutateAsync(undefined);
        } catch (e) {
            void message.error(errorMessage(e));
        }
    };

    return (
        <Section title={t("profile.email")}>
            <Typography.Paragraph>
                {t("profile.email.current")} <Typography.Text strong>{profile.email}</Typography.Text>
            </Typography.Paragraph>
            {profile.pendingEmail && (
                <Alert type="info" showIcon style={{ marginBottom: 12 }} title={t("profile.email.pending", profile.pendingEmail)}
                       action={<Button size="small" loading={cancel.isPending} onClick={() => void doCancel()}>{t("common.cancel")}</Button>} />
            )}
            <Errors list={errors} />
            <Form layout="vertical" requiredMark={false} onSubmitCapture={(e) => { e.preventDefault(); void submit(); }}>
                <Form.Item label={t("profile.email.new")} validateStatus={fe.email ? "error" : ""} help={fe.email?.message}>
                    <Controller name="email" control={control} render={({ field }) => (
                        <Input {...field} type="email" inputMode="email" autoComplete="email" />
                    )} />
                </Form.Item>
                <Form.Item label={t("profile.password.current")} validateStatus={fe.password ? "error" : ""}
                           help={fe.password?.message ?? t("profile.email.passwordHelp")}>
                    <Controller name="password" control={control} render={({ field }) => (
                        <Input.Password {...field} autoComplete="current-password" />
                    )} />
                </Form.Item>
                <Button type="primary" htmlType="submit" loading={isSubmitting}>{t("profile.email.submit")}</Button>
            </Form>
        </Section>
    );
}

const passwordSchema = z
    .object({
        currentPassword: z.string().min(1, required),
        newPassword: z.string().min(12, t("auth.password.rule")),
        confirm: z.string().min(1, required),
    })
    .refine((v) => v.newPassword === v.confirm, { path: ["confirm"], message: t("auth.password.mismatch") });

function PasswordCard() {
    const { message } = App.useApp();
    const change = useChangePassword();
    const [errors, setErrors] = useState<string[]>([]);
    const { control, handleSubmit, reset, setError, formState: { errors: fe, isSubmitting } } =
        useForm<z.infer<typeof passwordSchema>>({ resolver: zodResolver(passwordSchema),
            defaultValues: { currentPassword: "", newPassword: "", confirm: "" } });

    const submit = handleSubmit(async (v) => {
        setErrors([]);
        try {
            await change.mutateAsync({ currentPassword: v.currentPassword, newPassword: v.newPassword });
            reset();
            void message.success(t("profile.password.changed"));
        } catch (e) {
            setErrors(applyServerErrors(e, setError, ["currentPassword", "newPassword"]));
        }
    });

    return (
        <Section title={t("profile.password")}>
            <Errors list={errors} />
            <Form layout="vertical" requiredMark={false} onSubmitCapture={(e) => { e.preventDefault(); void submit(); }}>
                <Form.Item label={t("profile.password.current")} validateStatus={fe.currentPassword ? "error" : ""}
                           help={fe.currentPassword?.message}>
                    <Controller name="currentPassword" control={control} render={({ field }) => (
                        <Input.Password {...field} autoComplete="current-password" />
                    )} />
                </Form.Item>
                <Form.Item label={t("profile.password.new")} validateStatus={fe.newPassword ? "error" : ""}
                           help={fe.newPassword?.message ?? t("auth.password.rule")}>
                    <Controller name="newPassword" control={control} render={({ field }) => (
                        <Input.Password {...field} autoComplete="new-password" />
                    )} />
                </Form.Item>
                <Form.Item label={t("auth.password.confirm")} validateStatus={fe.confirm ? "error" : ""} help={fe.confirm?.message}>
                    <Controller name="confirm" control={control} render={({ field }) => (
                        <Input.Password {...field} autoComplete="new-password" />
                    )} />
                </Form.Item>
                <Typography.Paragraph type="secondary">{t("profile.password.othersSignedOut")}</Typography.Paragraph>
                <Button type="primary" htmlType="submit" loading={isSubmitting}>{t("profile.password.submit")}</Button>
            </Form>
        </Section>
    );
}

function DevicesCard() {
    const { message, modal } = App.useApp();
    const sessions = useSessions();
    const signOut = useSignOutSession();
    const signOutOthers = useSignOutOthers();
    const rows = sessions.data ?? [];
    const others = rows.filter((s) => !s.current).length;

    const askOne = (s: DeviceSession) => modal.confirm({
        title: t("profile.devices.signOut.title", s.device), content: t("profile.devices.signOut.text"),
        okText: t("profile.devices.signOut"), cancelText: t("common.cancel"),
        onOk: async () => {
            try {
                await signOut.mutateAsync(s.id);
                void message.success(t("profile.devices.signedOut", s.device));
            } catch (e) {
                void message.error(errorMessage(e));
            }
        },
    });
    const askOthers = () => modal.confirm({
        title: t("profile.devices.signOutOthers.title"), content: t("profile.devices.signOutOthers.text", others),
        okText: t("profile.devices.signOutOthers"), okButtonProps: { danger: true }, cancelText: t("common.cancel"),
        onOk: async () => {
            try {
                const result = await signOutOthers.mutateAsync(undefined);
                void message.success(t("profile.devices.signedOutOthers", result.signedOut));
            } catch (e) {
                void message.error(errorMessage(e));
            }
        },
    });

    return (
        <Section title={t("profile.devices")} extra={others > 0 && (
            <Button size="small" danger icon={<LogoutOutlined />} onClick={askOthers}>{t("profile.devices.signOutOthers")}</Button>
        )}>
            {sessions.error && <Alert type="error" showIcon title={errorMessage(sessions.error)} />}
            <Table<DeviceSession> rowKey="id" size="small" loading={sessions.isPending} dataSource={rows} pagination={false}
                                  scroll={{ x: 640 }} columns={[
                { title: t("profile.devices.device"), dataIndex: "device", render: (v: string, s) => (
                        <Space>{/Android|iPhone|iPad|mobile/i.test(v) ? <MobileOutlined /> : <LaptopOutlined />}{v}{s.current && <Tag color="blue">{t("profile.devices.current")}</Tag>}</Space>
                    ) },
                { title: t("activity.ip"), dataIndex: "ipAddress", render: (v: string | null) => v ?? "—" },
                { title: t("profile.devices.signedInAt"), dataIndex: "signedInAt", className: "fms-nowrap", render: (v: string) => formatDateTime(v) },
                { title: t("profile.devices.lastActivity"), dataIndex: "lastActivityAt", className: "fms-nowrap",
                    render: (v: string | null) => formatDateTime(v) },
                { title: "", key: "a", align: "right", render: (_, s) => (s.current ? null
                        : <Button size="small" onClick={() => askOne(s)}>{t("profile.devices.signOut")}</Button>) },
            ]} />
        </Section>
    );
}

function OwnActivity() {
    const activity = useProfileActivity();
    return <ActivityTable rows={activity.data ?? []} loading={activity.isPending} />;
}
