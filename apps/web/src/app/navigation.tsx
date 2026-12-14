import type { ReactNode } from "react";
import {
    BankOutlined,
    BarChartOutlined,
    FundProjectionScreenOutlined,
    CalculatorOutlined,
    CarOutlined,
    CreditCardOutlined,
    WalletOutlined,
    DashboardOutlined,
    FileTextOutlined,
    MoneyCollectOutlined,
    SettingOutlined,
    SolutionOutlined,
    SwapOutlined,
    TeamOutlined,
    ToolOutlined,
    UserOutlined,
    UsergroupAddOutlined,
} from "@ant-design/icons";
import type { Me } from "../lib/session";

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
    /** Only these roles see the entry (the server enforces the same rule). */
    roles?: Me["role"][];
    /** A page with a title but no entry in the sidebar (reached from the user menu). */
    hidden?: boolean;
}

/** Mirror of the desktop AppRoutes: same entries, same order, same sections. */
export const NAV_ITEMS: NavItem[] = [
    { id: "dashboard", path: "/", labelKey: "nav.dashboard", icon: <DashboardOutlined />, section: "nav.section.operations", ready: true },
    { id: "cash", path: "/cash", labelKey: "nav.cash", icon: <CalculatorOutlined />, section: "nav.section.operations", ready: true },
    { id: "collections", path: "/collections", labelKey: "nav.collections", icon: <MoneyCollectOutlined />, section: "nav.section.operations", ready: true },
    { id: "transactions", path: "/transactions", labelKey: "nav.transactions", icon: <SwapOutlined />, section: "nav.section.operations", ready: true },

    { id: "vehicles", path: "/vehicles", labelKey: "nav.vehicles", icon: <CarOutlined />, section: "nav.section.fleet", ready: true },
    { id: "drivers", path: "/drivers", labelKey: "nav.drivers", icon: <TeamOutlined />, section: "nav.section.fleet", ready: true },
    { id: "maintenance", path: "/maintenance", labelKey: "nav.maintenance", icon: <ToolOutlined />, section: "nav.section.fleet", ready: true },
    { id: "documents", path: "/documents", labelKey: "nav.documents", icon: <FileTextOutlined />, section: "nav.section.fleet", ready: true },

    { id: "accounts", path: "/accounts", labelKey: "nav.accounts", icon: <BankOutlined />, section: "nav.section.finance", ready: true },
    { id: "payroll", path: "/payroll", labelKey: "nav.payroll", icon: <SolutionOutlined />, section: "nav.section.finance", ready: true },
    { id: "loans", path: "/loans", labelKey: "nav.loans", icon: <CreditCardOutlined />, section: "nav.section.finance", ready: true },
    { id: "funds", path: "/funds", labelKey: "nav.funds", icon: <WalletOutlined />, section: "nav.section.finance", ready: true,
        roles: ["OWNER", "ACCOUNTANT"] },

    { id: "reports", path: "/reports", labelKey: "nav.reports", icon: <BarChartOutlined />, section: "nav.section.analysis", ready: true,
        roles: ["OWNER", "ACCOUNTANT"] },
    { id: "planning", path: "/planning", labelKey: "nav.planning", icon: <FundProjectionScreenOutlined />,
        section: "nav.section.analysis", ready: true, roles: ["OWNER", "ACCOUNTANT"] },

    { id: "team", path: "/team", labelKey: "nav.team", icon: <UsergroupAddOutlined />, section: "footer", ready: true, roles: ["OWNER"] },
    { id: "settings", path: "/settings", labelKey: "nav.settings", icon: <SettingOutlined />, section: "footer", ready: true },
    { id: "profile", path: "/profile", labelKey: "nav.profile", icon: <UserOutlined />, section: "footer", ready: true, hidden: true },
];

export const SECTIONS: SectionKey[] = [
    "nav.section.operations",
    "nav.section.fleet",
    "nav.section.finance",
    "nav.section.analysis",
];

/** Entries of the sidebar for a role. */
export function visibleItems(role: Me["role"] | undefined): NavItem[] {
    return NAV_ITEMS.filter((i) => !i.hidden && (!i.roles || (role !== undefined && i.roles.includes(role))));
}

/** Nav entry for a pathname ("/vehicles/12" belongs to "vehicles"). */
export function navItemFor(pathname: string): NavItem | undefined {
    if (pathname === "/") {
        return NAV_ITEMS[0];
    }
    return NAV_ITEMS.find((item) => item.path !== "/" && (pathname === item.path || pathname.startsWith(item.path + "/")));
}
