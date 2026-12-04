import type { ReactNode } from "react";
import {
    BankOutlined,
    BarChartOutlined,
    CalculatorOutlined,
    CarOutlined,
    CreditCardOutlined,
    DashboardOutlined,
    FileTextOutlined,
    MoneyCollectOutlined,
    SettingOutlined,
    SolutionOutlined,
    SwapOutlined,
    TeamOutlined,
    ToolOutlined,
} from "@ant-design/icons";

export type SectionKey = "nav.section.operations" | "nav.section.fleet" | "nav.section.finance" | "nav.section.analysis";

export interface NavItem {
    /** Stable id, same as the desktop route id (and the future permission name). */
    id: string;
    path: string;
    labelKey: string;
    icon: ReactNode;
    /** Group in the sidebar; "footer" items sit at the bottom. */
    section: SectionKey | "footer";
    /** Built in this slice; the others show a "coming soon" page. */
    ready: boolean;
}

/** Mirror of the desktop AppRoutes: same entries, same order, same sections. */
export const NAV_ITEMS: NavItem[] = [
    { id: "dashboard", path: "/", labelKey: "nav.dashboard", icon: <DashboardOutlined />, section: "nav.section.operations", ready: false },
    { id: "cash", path: "/cash", labelKey: "nav.cash", icon: <CalculatorOutlined />, section: "nav.section.operations", ready: false },
    { id: "collections", path: "/collections", labelKey: "nav.collections", icon: <MoneyCollectOutlined />, section: "nav.section.operations", ready: false },
    { id: "transactions", path: "/transactions", labelKey: "nav.transactions", icon: <SwapOutlined />, section: "nav.section.operations", ready: false },

    { id: "vehicles", path: "/vehicles", labelKey: "nav.vehicles", icon: <CarOutlined />, section: "nav.section.fleet", ready: true },
    { id: "drivers", path: "/drivers", labelKey: "nav.drivers", icon: <TeamOutlined />, section: "nav.section.fleet", ready: false },
    { id: "maintenance", path: "/maintenance", labelKey: "nav.maintenance", icon: <ToolOutlined />, section: "nav.section.fleet", ready: false },
    { id: "documents", path: "/documents", labelKey: "nav.documents", icon: <FileTextOutlined />, section: "nav.section.fleet", ready: false },

    { id: "accounts", path: "/accounts", labelKey: "nav.accounts", icon: <BankOutlined />, section: "nav.section.finance", ready: false },
    { id: "payroll", path: "/payroll", labelKey: "nav.payroll", icon: <SolutionOutlined />, section: "nav.section.finance", ready: false },
    { id: "loans", path: "/loans", labelKey: "nav.loans", icon: <CreditCardOutlined />, section: "nav.section.finance", ready: false },

    { id: "reports", path: "/reports", labelKey: "nav.reports", icon: <BarChartOutlined />, section: "nav.section.analysis", ready: false },

    { id: "settings", path: "/settings", labelKey: "nav.settings", icon: <SettingOutlined />, section: "footer", ready: true },
];

export const SECTIONS: SectionKey[] = [
    "nav.section.operations",
    "nav.section.fleet",
    "nav.section.finance",
    "nav.section.analysis",
];

/** Nav entry for a pathname ("/vehicles/12" belongs to "vehicles"). */
export function navItemFor(pathname: string): NavItem | undefined {
    if (pathname === "/") {
        return NAV_ITEMS[0];
    }
    return NAV_ITEMS.find((item) => item.path !== "/" && (pathname === item.path || pathname.startsWith(item.path + "/")));
}
