import { Button, Modal, Typography } from "antd";
import { ClockCircleOutlined } from "@ant-design/icons";
import { useIdleLogout } from "../useIdleLogout";
import { t } from "@/i18n/t.ts";

/** Inactivity sign-out of the signed-in area, with its warning (the delay comes from Settings › Security). */
export function IdleWarning({ timeoutMinutes }: { timeoutMinutes: number }) {
    const { phase, stay, signOutNow } = useIdleLogout(timeoutMinutes);
    const seconds = phase.kind === "warning" ? Math.ceil(phase.remainingMs / 1000) : 0;
    return (
        <Modal
            open={phase.kind === "warning"}
            title={<span><ClockCircleOutlined style={{ marginInlineEnd: 8 }} />{t("idle.title")}</span>}
            closable={false}
            mask={{ closable: false }}
            keyboard={false}
            footer={[
                <Button key="out" onClick={signOutNow}>{t("idle.signOut")}</Button>,
                <Button key="stay" type="primary" onClick={stay} autoFocus>{t("idle.stay")}</Button>,
            ]}
        >
            <Typography.Paragraph>{t("idle.text", seconds, timeoutMinutes)}</Typography.Paragraph>
        </Modal>
    );
}
