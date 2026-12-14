import { useEffect, useState, type ReactNode } from "react";
import { Alert, App, Avatar, Button, Card, Empty, Form, Input, Skeleton, Space, Tabs, Tag, Typography } from "antd";
import { ClockCircleOutlined, HistoryOutlined, IdcardOutlined, LaptopOutlined, LockOutlined, LogoutOutlined, MailOutlined,
    MobileOutlined, PhoneOutlined, SafetyCertificateOutlined } from "@ant-design/icons";
import { Controller, useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { useCancelEmailChange, useChangePassword, useProfile, useProfileActivity, useRequestEmailChange, useSessions,
    useSignOutOthers, useSignOutSession, useUpdateProfile, type DeviceSession, type Profile } from "./api";
import { ActivityTable } from "../team/Activity";
import { initials } from "@/app/layout/UserMenu";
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

/** A titled block of the profile: title, one line saying what it is for, then its content. */
function Section({ title, description, children, extra }:
                 { title: string; description?: string; children: ReactNode; extra?: ReactNode }) {
    return (
        <Card className="fms-profile-card" title={
               <div className="fms-profile-card-head">
                   <span>{title}</span>
                   {description && <Typography.Text type="secondary" className="fms-profile-card-sub">{description}</Typography.Text>}
               </div>
           } extra={extra}>
            {children}
        </Card>
    );
}

type ProfileTab = "account" | "security" | "activity";

/**
 * Profile of the signed-in member (ADR SaaS-008): a header with who he is, then three tabs — his details (name,
 * phone, e-mail address changed once the link sent to the new address is opened), his security (password, the
 * devices signed in) and his own activity.
 */
export function ProfilePage() {
    const profile = useProfile();
    const [tab, setTab] = useState<ProfileTab>("account");
    if (profile.error) {
        return <div className="fms-panel"><Alert type="error" showIcon title={errorMessage(profile.error)} /></div>;
    }
    if (!profile.data) {
        return <div className="fms-panel"><Skeleton avatar active paragraph={{ rows: 6 }} /></div>;
    }
    const p = profile.data;
    return (
        <div className="fms-profile">
            <ProfileHeader profile={p} />
            <Tabs className="fms-profile-tabs" activeKey={tab} onChange={(k) => setTab(k as ProfileTab)} items={[
                { key: "account", label: <span><IdcardOutlined /> {t("profile.tab.account")}</span>, children: (
                        <div className="fms-profile-columns">
                            <IdentityCard profile={p} />
                            <EmailCard profile={p} />
                        </div>
                    ) },
                { key: "security", label: <span><SafetyCertificateOutlined /> {t("profile.tab.security")}</span>, children: (
                        <div className="fms-profile-columns">
                            <PasswordCard />
                            <DevicesCard />
                        </div>
                    ) },
                { key: "activity", label: <span><HistoryOutlined /> {t("profile.tab.activity")}</span>, children: (
                        <Section title={t("profile.activity")} description={t("profile.activity.description")}>
                            <OwnActivity />
                        </Section>
                    ) },
            ]} />
        </div>
    );
}

/** Who he is at a glance: initials, name, role, organisation, contact, salaried, last sign-in. */
function ProfileHeader({ profile }: { profile: Profile }) {
    const { me } = useSession();
    return (
        <div className="fms-profile-header">
            <Avatar size={72} className="fms-profile-avatar">{initials(profile.fullName)}</Avatar>
            <div className="fms-profile-who">
                <Space size={10} wrap align="center">
                    <Typography.Title level={3} style={{ margin: 0 }}>{profile.fullName}</Typography.Title>
                    <Tag color="blue" className="fms-profile-role">{t(`enum.Role.${profile.role}`)}</Tag>
                    {profile.salaried && <Tag>{t("profile.salaried.tag")}</Tag>}
                </Space>
                {me && <Typography.Text type="secondary">{me.organisation.name}</Typography.Text>}
                <div className="fms-profile-facts">
                    <span><MailOutlined /> {profile.email}</span>
                    <span><PhoneOutlined /> {profile.phone ?? t("profile.phone.none")}</span>
                    {profile.lastLoginAt && <span><ClockCircleOutlined /> {t("profile.lastLogin", formatDateTime(profile.lastLoginAt))}</span>}
                </div>
            </div>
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
        <Section title={t("profile.identity")} description={t("profile.identity.description")}>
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
                <Form.Item label={t("profile.salaried")}>
                    <SalariedLine profile={profile} />
                </Form.Item>
                <div className="fms-profile-actions">
                    <Button type="primary" htmlType="submit" loading={isSubmitting} disabled={!isDirty}>{t("common.save")}</Button>
                </div>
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
        <Section title={t("profile.email")} description={t("profile.email.description")}>
            <div className="fms-profile-current">
                <MailOutlined />
                <div>
                    <Typography.Text type="secondary">{t("profile.email.current")}</Typography.Text>
                    <div><Typography.Text strong>{profile.email}</Typography.Text></div>
                </div>
            </div>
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
                <div className="fms-profile-actions">
                    <Button type="primary" htmlType="submit" loading={isSubmitting}>{t("profile.email.submit")}</Button>
                </div>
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
        <Section title={t("profile.password")} description={t("profile.password.description")}>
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
                <Alert type="info" showIcon icon={<LockOutlined />} style={{ marginBottom: 16 }} title={t("profile.password.othersSignedOut")} />
                <div className="fms-profile-actions">
                    <Button type="primary" htmlType="submit" loading={isSubmitting}>{t("profile.password.submit")}</Button>
                </div>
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
        <Section title={t("profile.devices")} description={t("profile.devices.description")}>
            {sessions.error && <Alert type="error" showIcon title={errorMessage(sessions.error)} />}
            {sessions.isPending ? <Skeleton active /> : rows.length === 0 ? <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} /> : (
                <ul className="fms-profile-devices">
                    {rows.map((s) => (
                        <li key={s.id} className={s.current ? "fms-profile-device fms-profile-device-current" : "fms-profile-device"}>
              <span className="fms-profile-device-icon" aria-hidden>
                {/Android|iPhone|iPad|mobile/i.test(s.device) ? <MobileOutlined /> : <LaptopOutlined />}
              </span>
                            <div className="fms-profile-device-text">
                                <Space size={8} wrap>
                                    <Typography.Text strong>{s.device}</Typography.Text>
                                    {s.current && <Tag color="green">{t("profile.devices.current")}</Tag>}
                                </Space>
                                <Typography.Text type="secondary" className="fms-profile-device-meta">
                                    {[s.ipAddress, t("profile.devices.since", formatDateTime(s.signedInAt)),
                                        s.lastActivityAt ? t("profile.devices.seen", formatDateTime(s.lastActivityAt)) : null]
                                        .filter(Boolean).join(" · ")}
                                </Typography.Text>
                            </div>
                            {!s.current && <Button size="small" onClick={() => askOne(s)}>{t("profile.devices.signOut")}</Button>}
                        </li>
                    ))}
                </ul>
            )}
            {others > 0 && (
                <div className="fms-profile-actions">
                    <Button danger icon={<LogoutOutlined />} onClick={askOthers}>{t("profile.devices.signOutOthers")}</Button>
                </div>
            )}
        </Section>
    );
}

function OwnActivity() {
    const activity = useProfileActivity();
    return <ActivityTable rows={activity.data ?? []} loading={activity.isPending} />;
}
