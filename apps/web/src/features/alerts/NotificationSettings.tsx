import { useState } from "react";
import { Alert, App, Button, Space, Switch, Typography } from "antd";
import { BellOutlined } from "@ant-design/icons";
import * as browser from "./notifications";
import { t } from "@/i18n/t.ts";

/**
 * Settings › Notifications: browser notifications of new alerts, opt-in per browser (stored in this browser only,
 * nothing on the server). The permission is asked on the user's click, as browsers require.
 */
export function NotificationSettings() {
    const { message } = App.useApp();
    const [state, setState] = useState(browser.support());
    const [on, setOn] = useState(browser.enabled());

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
        void message.success(t(checked ? "alert.notify.on" : "alert.notify.off"));
    };

    const test = () => {
        try {
            new Notification(t("alert.notify.testTitle"), { body: t("alert.notify.testBody"), icon: "/images/fms-logo-256.png" });
        } catch {
            // some mobile browsers only notify from a service worker
        }
    };

    const active = on && state === "granted";
    return (
        <Space orientation="vertical" size={16} style={{ width: "100%", maxWidth: 760 }}>
            <section className="fms-panel fms-2fa">
                <div className="fms-2fa-icon"><BellOutlined /></div>
                <div className="fms-2fa-body">
                    <Typography.Title level={5} style={{ marginTop: 0 }}>{t("alert.notify.title")}</Typography.Title>
                    <Typography.Paragraph type="secondary">{t("alert.notify.help")}</Typography.Paragraph>
                    {state === "unsupported" ? (
                        <Alert type="info" showIcon title={t("alert.notify.unsupported")} />
                    ) : (
                        <Space orientation="vertical" size={12}>
                            {state === "denied" && <Alert type="warning" showIcon title={t("alert.notify.denied")} />}
                            <Space>
                                <Switch id="browser-notifications" checked={active} disabled={state === "denied"}
                                        onChange={(c) => void toggle(c)} />
                                <label htmlFor="browser-notifications">{t(active ? "alert.notify.on" : "alert.notify.off")}</label>
                            </Space>
                            {active && <Button onClick={test}>{t("alert.notify.test")}</Button>}
                        </Space>
                    )}
                </div>
            </section>
        </Space>
    );
}

/** One line in the bell drawer: where notifications stand in this browser, and the way to Settings. */
export function NotificationStatus({ onOpenSettings }: { onOpenSettings: () => void }) {
    const state = browser.support();
    if (state === "unsupported") {
        return null;
    }
    const label = state === "denied" ? "alert.notify.blockedHint" : browser.enabled() ? "alert.notify.on" : "alert.notify.off";
    return (
        <div className="fms-alert-notify">
            <Typography.Text type="secondary"><BellOutlined /> {t(label)}</Typography.Text>
            <Button type="link" size="small" onClick={onOpenSettings}>{t("alert.notify.settings")}</Button>
        </div>
    );
}
