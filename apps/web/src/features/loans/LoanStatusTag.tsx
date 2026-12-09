import { Tag } from "antd";
import type { Loan } from "./types";
import { t } from "@/i18n/t.ts";

/** State of a loan; an active loan with an unpaid instalment past due shows "late". */
export function LoanStatusTag({ loan }: { loan: Pick<Loan, "status" | "overdueCount"> }) {
    if (loan.status === "ACTIVE" && loan.overdueCount > 0) {
        return <Tag color="red">{t("loan.status.overdue")}</Tag>;
    }
    const colors = { ACTIVE: "blue", REPAID: "green", CANCELLED: undefined } as const;
    return <Tag color={colors[loan.status]}>{t(`enum.LoanStatus.${loan.status}`)}</Tag>;
}
