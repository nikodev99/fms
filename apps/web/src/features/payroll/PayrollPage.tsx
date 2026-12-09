import { Alert, Tabs } from "antd";
import { getRouteApi } from "@tanstack/react-router";
import { PayslipsTab } from "./PayslipsTab";
import { AdvancesTab } from "./AdvancesTab";
import { ModuleReadOnlyNotice, useModuleAccess } from "@/components/fleet/access";
import { t } from "@/i18n/t";

const route = getRouteApi("/app/payroll");

/**
 * Finance › Payroll (desktop PayrollModuleScreen): monthly payslips (owner and accountant only: salaries are personal
 * data) and salary advances (the treasury roles).
 */
export function PayrollPage() {
    const search = route.useSearch();
    const navigate = route.useNavigate();
    const payroll = useModuleAccess("PAYROLL");
    const readsPayslips = payroll.loading || payroll.editable || payroll.reason === "SUBSCRIPTION";
    const tab = !readsPayslips ? "advances" : search.tab ?? "payslips";

    const items = [
        ...(readsPayslips ? [{ key: "payslips", label: t("payroll.tab.payslips"), children: (
                <>
                    <ModuleReadOnlyNotice area="PAYROLL" />
                    <PayslipsTab />
                </>
            ) }] : []),
        { key: "advances", label: t("payroll.tab.advances"), children: (
                <>
                    <ModuleReadOnlyNotice area="TREASURY" />
                    <AdvancesTab />
                </>
            ) },
    ];

    return (
        <div className="fms-panel">
            {!readsPayslips && <Alert type="info" showIcon style={{ marginBottom: 16 }} title={t("payroll.restricted")} />}
            <Tabs activeKey={tab} items={items} destroyOnHidden
                  onChange={(k) => void navigate({ to: "/payroll", search: { tab: k === "payslips" ? undefined : "advances" } })} />
        </div>
    );
}
