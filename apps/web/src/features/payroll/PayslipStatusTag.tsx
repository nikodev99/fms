import { Tag } from "antd";
import dayjs from "dayjs";
import type { PayslipStatus } from "./types";
import { t } from "@/i18n/t.ts";

const COLORS: Record<PayslipStatus, string | undefined> = {
    DRAFT: "gold",
    VALIDATED: "blue",
    PAID: "green",
    CANCELLED: undefined,
};

export function PayslipStatusTag({ status }: { status: PayslipStatus }) {
    return <Tag color={COLORS[status]}>{t(`enum.PayslipStatus.${status}`)}</Tag>;
}

/** "2026-11" → "novembre 2026". */
export function monthLabel(period: string): string {
    return dayjs(`${period}-01`).locale("fr").format("MMMM YYYY");
}
