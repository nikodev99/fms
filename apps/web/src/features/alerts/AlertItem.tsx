import { App, Button, Space, Tag, Typography } from "antd";
import { EditOutlined, StopOutlined } from "@ant-design/icons";
import { useRouter } from "@tanstack/react-router";
import { alertDetail, alertTitle, useOutOfService } from "./api";
import { fixLocation, type AppAlert } from "./types";
import { errorMessage } from "@/lib/errors.ts";
import { t } from "@/i18n/t.ts";

const COLORS: Record<AppAlert["severity"], string> = { CRITICAL: "red", WARNING: "gold", INFO: "blue" };

/**
 * One alert with its ways out: "Update" opens the module where it is fixed; for a critical alert about a vehicle or a
 * driver, "Put out of service" / "Suspend the driver" (desktop AlertGate).
 */
export function AlertItem({ alert, onNavigate }: { alert: AppAlert; onNavigate?: () => void }) {
    const { message } = App.useApp();
    const router = useRouter();
    const outOfService = useOutOfService();
    const critical = alert.severity === "CRITICAL";

    const update = () => {
        onNavigate?.();
        router.history.push(fixLocation(alert).href);
    };

    const off = async () => {
        try {
            const result = await outOfService.mutateAsync(alert.key);
            void message.success(t("alert.outOfService.done", result.name));
        } catch (error) {
            void message.error(errorMessage(error));
        }
    };

    return (
        <div className={`fms-alert-item fms-alert-${alert.severity.toLowerCase()}`}>
            <Space orientation="vertical" size={2} style={{ width: "100%" }}>
                <Space size={6} wrap>
                    <Tag color={COLORS[alert.severity]}>{t(`alert.severity.${alert.severity}`)}</Tag>
                    <Typography.Text strong>{alertTitle(alert)}</Typography.Text>
                </Space>
                <Typography.Text type="secondary">{alertDetail(alert)}</Typography.Text>
                {!alert.canFix && <Typography.Text type="secondary" italic>{t("alert.cannotFix")}</Typography.Text>}
            </Space>
            {alert.canFix && (
                <Space className="fms-alert-actions" wrap>
                    {critical && alert.outOfService && (
                        <Button danger size="small" icon={<StopOutlined />} loading={outOfService.isPending} onClick={() => void off()}>
                            {alert.outOfService === "VEHICLE" ? t("alert.outOfService") : t("alert.suspendDriver")}
                        </Button>
                    )}
                    <Button type="primary" size="small" icon={<EditOutlined />} onClick={update}>{t("alert.update")}</Button>
                </Space>
            )}
        </div>
    );
}
