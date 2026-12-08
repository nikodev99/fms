import { Tabs } from "antd";
import { getRouteApi } from "@tanstack/react-router";
import { DailyPointTab } from "./DailyPointTab";
import { ClosingTab } from "./ClosingTab";
import { ModuleReadOnlyNotice } from "@/components/fleet/access";
import { t } from "@/i18n/t";

const route = getRouteApi("/app/cash");

/** Operations › Cash desk: the day's daily point and the closings of the cash periods (desktop CashModuleScreen). */
export function CashPage() {
    const search = route.useSearch();
    const navigate = route.useNavigate();
    const tab = search.tab ?? "point";
    return (
        <div className="fms-panel">
            <ModuleReadOnlyNotice area="CASH" />
            <Tabs activeKey={tab} destroyOnHidden
                  onChange={(k) => void navigate({ to: "/cash", search: { tab: k === "point" ? undefined : "closings" } })}
                  items={[
                      { key: "point", label: t("cash.tab.point"), children: <DailyPointTab /> },
                      { key: "closings", label: t("cash.tab.closing"), children: <ClosingTab /> },
                  ]} />
        </div>
    );
}
