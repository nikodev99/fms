import type { ReactNode } from "react";
import { Typography } from "antd";

/** A figure at the top of a finance page (consolidated cash, received today, difference…). */
export function Kpi({ label, value, caption, tone }: {
    label: ReactNode;
    value: ReactNode;
    caption?: ReactNode;
    tone?: "positive" | "negative" | "warning";
}) {
    return (
        <div className={`fms-kpi${tone ? ` fms-kpi-${tone}` : ""}`}>
            <Typography.Text type="secondary" className="fms-kpi-label">{label}</Typography.Text>
            <div className="fms-kpi-value">{value}</div>
            {caption && <Typography.Text type="secondary" className="fms-kpi-caption">{caption}</Typography.Text>}
        </div>
    );
}

export function Kpis({ children }: { children: ReactNode }) {
    return <div className="fms-kpis">{children}</div>;
}
