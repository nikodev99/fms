import { useEffect, useMemo, useRef, useState } from "react";
import { Alert, Badge, Button, Drawer, Empty, Modal, Space, Switch, Tooltip, Typography } from "antd";
import { BellOutlined, WarningFilled } from "@ant-design/icons";
import { useRouter, useRouterState } from "@tanstack/react-router";
import { alertDetail, alertTitle, useAlerts } from "./api.ts";
import { AlertItem } from "./AlertItem";
import { fixLocation, fixPaths, onFixPath, type AppAlert } from "./types";
import * as browser from "./notifications.ts";
import { useSession } from "@/lib/session.ts";
import { t } from "@/i18n/t.ts";

/** Header bell: count of alerts, the list, and the browser notifications switch. */
export function AlertBell() {
    const { data } = useAlerts();
    const [open, setOpen] = useState(false);
    const alerts = data ?? [];
    const critical = alerts.filter((a) => a.severity === "CRITICAL").length;
    return (
        <>
            <Tooltip title={t("alert.center")}>
                <Badge count={alerts.length} size="small" color={critical > 0 ? "#cf1322" : "#d48806"} offset={[-4, 4]}>
                    <Button type="text" aria-label={t("alert.center")} icon={<BellOutlined />} onClick={() => setOpen(true)} />
                </Badge>
            </Tooltip>
            <Drawer title={t("alert.center")} open={open} onClose={() => setOpen(false)} size={460}>
                <NotificationSwitch />
                {alerts.length === 0 ? (
                    <Empty description={t("alert.none")} />
                ) : (
                    <Space orientation="vertical" size={10} style={{ width: "100%" }}>
                        {alerts.map((a) => <AlertItem key={a.key} alert={a} onNavigate={() => setOpen(false)} />)}
                    </Space>
                )}
            </Drawer>
        </>
    );
}

/** Opt-in, per browser: the permission is asked on the user's click, as browsers require. */
function NotificationSwitch() {
    const [state, setState] = useState(browser.support());
    const [on, setOn] = useState(browser.enabled());
    if (state === "unsupported") {
        return null;
    }
    const toggle = async (checked: boolean) => {
        if (checked && Notification.permission !== "granted") {
            const answer = await Notification.requestPermission();
            setState(answer);
            if (answer !== "granted") {
                return;
            }
        }
        browser.setEnabled(checked);
        setOn(checked);
    };
    return (
        <div className="fms-alert-notify">
            <Space align="start">
                <Switch size="small" checked={on && state === "granted"} onChange={(c) => void toggle(c)} disabled={state === "denied"}
                        id="browser-notifications" />
                <div>
                    <label htmlFor="browser-notifications"><Typography.Text strong>{t("alert.notify.title")}</Typography.Text></label>
                    <Typography.Paragraph type="secondary" style={{ margin: 0 }}>
                        {state === "denied" ? t("alert.notify.denied") : t("alert.notify.help")}
                    </Typography.Paragraph>
                </div>
            </Space>
        </div>
    );
}

/**
 * Critical alerts block the member who can fix them (desktop AlertGate): outside the pages where they are fixed (plus
 * vehicles and drivers), a dialog that cannot be closed. The others see a banner. Also shows the browser
 * notifications of new alerts.
 */
export function AlertGate() {
    const { data } = useAlerts();
    const pathname = useRouterState({ select: (s) => s.location.pathname });
    const alerts = data ?? [];
    const blocking = useMemo(() => alerts.filter((a) => a.blocking), [alerts]);
    const paths = useMemo(() => fixPaths(blocking), [blocking]);
    const blocked = blocking.length > 0 && !onFixPath(pathname, paths);
    useBrowserNotifications(alerts);

    return (
        <Modal
            open={blocked}
            closable={false}
            mask={{ closable: false }}
            keyboard={false}
            footer={null}
            width={640}
            title={<Space><WarningFilled style={{ color: "#cf1322" }} />{t("alert.blocking.title", blocking.length)}</Space>}
        >
            <Typography.Paragraph>{t("alert.blocking.text")}</Typography.Paragraph>
            <Space orientation="vertical" size={10} style={{ width: "100%", maxHeight: 420, overflowY: "auto" }}>
                {blocking.map((a) => <AlertItem key={a.key} alert={a} />)}
            </Space>
        </Modal>
    );
}

/** Banner above the page: critical alerts that block nobody here (role) or are being fixed on this page. */
export function AlertBanner() {
    const { data } = useAlerts();
    const router = useRouter();
    const critical = (data ?? []).filter((a) => a.severity === "CRITICAL");
    if (critical.length === 0) {
        return null;
    }
    const fixable = critical.filter((a) => a.canFix);
    if (fixable.length > 0) {
        const first = fixable[0] as AppAlert;
        return (
            <Alert type="error" showIcon className="fms-alert-banner"
                   title={t("alert.banner.fix", fixable.length, alertTitle(first))}
                   action={<Button size="small" onClick={() => router.history.push(fixLocation(first).href)}>{t("alert.update")}</Button>} />
        );
    }
    return <Alert type="warning" showIcon className="fms-alert-banner" title={t("alert.banner.others", critical.length)} />;
}

/** System notifications of alerts this browser has not shown yet, while a FMS tab is open. */
function useBrowserNotifications(alerts: AppAlert[]) {
    const { me } = useSession();
    const router = useRouter();
    const loaded = useRef(false);
    useEffect(() => {
        const organisationId = me?.organisation.id;
        if (organisationId === undefined || (!loaded.current && alerts.length === 0)) {
            return;
        }
        loaded.current = true;
        const seen = browser.readSeen(organisationId);
        const fresh = browser.unseen(alerts, seen);
        browser.writeSeen(organisationId, browser.remember(alerts));
        if (!browser.enabled() || fresh.length === 0) {
            return;
        }
        const planned = browser.plan(fresh, (a) => ({ title: alertTitle(a), detail: alertDetail(a) }),
            (critical, total) => ({ title: t("alert.notify.summary", total), body: t("alert.notify.summaryBody", critical) }));
        for (const p of planned) {
            try {
                const n = new Notification(p.title, { body: p.body, tag: p.tag, icon: "/images/fms-logo-256.png" });
                n.onclick = () => {
                    window.focus();
                    router.history.push(p.alert ? fixLocation(p.alert).href : "/");
                    n.close();
                };
            } catch {
                // some mobile browsers only notify from a service worker: the bell still shows the alert
            }
        }
    }, [alerts, me?.organisation.id]);
}
