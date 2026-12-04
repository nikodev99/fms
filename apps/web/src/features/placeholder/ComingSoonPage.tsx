import { Result } from "antd";
import { ClockCircleOutlined } from "@ant-design/icons";
import { t } from "@/i18n/t.ts";

export function ComingSoonPage({ labelKey }: { labelKey: string }) {
    return (
        <div className="fms-panel">
            <Result icon={<ClockCircleOutlined />} title={t("comingSoon.title")} subTitle={t("comingSoon.text", t(labelKey))} />
        </div>
    );
}
