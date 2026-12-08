import { Button, Dropdown, Layout, Menu, Tag, Tooltip, Typography, type MenuProps } from "antd";
import {
    DesktopOutlined,
    MenuFoldOutlined,
    MenuUnfoldOutlined,
    MoonOutlined,
    SunOutlined,
} from "@ant-design/icons";
import { Outlet, useRouter, useRouterState } from "@tanstack/react-router";
import { NAV_ITEMS, SECTIONS, navItemFor, type NavItem } from "../navigation";
import { useSidebarCollapse } from "../useSidebarCollapse";
import { useThemeMode, type ThemeMode } from "../theme";
import { SubscriptionBadge } from "./SubscriptionBadge";
import { UserMenu } from "./UserMenu";
import { SubscriptionGate } from "../SubscriptionGate";
import { useRequireSession } from "../useRequireSession";
import { t } from "@/i18n/t.ts";
import { Logo } from "./Logo";
import {useSession} from "@/lib/session.ts";
import {IdleWarning} from "@/app/layout/IdleWarning.tsx";
import {AlertBanner, AlertBell, AlertGate} from "@/features/alerts/AlertCenter.tsx";

const { Sider, Header, Content } = Layout;

function toMenuItem(item: NavItem): NonNullable<MenuProps["items"]>[number] {
    return { key: item.id, icon: item.icon, label: t(item.labelKey) };
}

const THEME_ICONS: Record<ThemeMode, React.ReactNode> = {
    light: <SunOutlined />,
    dark: <MoonOutlined />,
    system: <DesktopOutlined />,
};

/** Sidebar widths (px), expanded and collapsed to icons; the main area is offset by the same amount. */
const SIDER_WIDTH = 232;
const SIDER_COLLAPSED = 64;

export function AppShell() {
    useRequireSession();
    const { me } = useSession();
    const router = useRouter();
    const pathname = useRouterState({ select: (s) => s.location.pathname });
    const current = navItemFor(pathname);
    const { collapsed, toggle, onBreakpoint } = useSidebarCollapse();
    const { mode, setMode } = useThemeMode();

    const mainItems: MenuProps["items"] = SECTIONS.map((section) => ({
        type: "group" as const,
        key: section,
        label: collapsed ? null : t(section),
        children: NAV_ITEMS.filter((i) => i.section === section).map(toMenuItem),
    }));
    const footerItems: MenuProps["items"] = NAV_ITEMS.filter((i) => i.section === "footer").map(toMenuItem);

    const go: MenuProps["onClick"] = ({ key }) => {
        const target = NAV_ITEMS.find((i) => i.id === key);
        if (target && target.path !== pathname) {
            router.history.push(target.path);
        }
    };

    const selected = current ? [current.id] : [];

    const themeMenu: MenuProps = {
        selectable: true,
        selectedKeys: [mode],
        items: (["light", "dark", "system"] as const).map((m) => ({ key: m, icon: THEME_ICONS[m], label: t(`theme.${m}`) })),
        onClick: ({ key }) => setMode(key as ThemeMode),
    };

    return (
        <Layout hasSider style={{ minHeight: "100vh" }}>
            {me && <IdleWarning timeoutMinutes={me.idleTimeoutMinutes ?? 30} />}
            {me && <AlertGate />}
            <Sider
                className="fms-sider"
                width={SIDER_WIDTH}
                collapsedWidth={SIDER_COLLAPSED}
                collapsible
                collapsed={collapsed}
                trigger={null}
                breakpoint="lg"
                onBreakpoint={onBreakpoint}
            >
                <div className="fms-sider-inner">
                    <Logo collapsed={collapsed} />
                    <Menu
                        className="fms-sider-menu"
                        theme="dark"
                        mode="inline"
                        items={mainItems}
                        selectedKeys={selected}
                        onClick={go}
                    />
                    <Menu
                        className="fms-sider-footer"
                        theme="dark"
                        mode="inline"
                        items={footerItems}
                        selectedKeys={selected}
                        onClick={go}
                    />
                </div>
            </Sider>

            {/* The sidebar is fixed (out of the flow): the page keeps its width free with this margin. */}
            <Layout className="fms-main" style={{ marginInlineStart: collapsed ? SIDER_COLLAPSED : SIDER_WIDTH }}>
                <Header className="fms-header">
                    <Tooltip title={collapsed ? t("shell.expand") : t("shell.collapse")}>
                        <Button
                            type="text"
                            aria-label={collapsed ? t("shell.expand") : t("shell.collapse")}
                            icon={collapsed ? <MenuUnfoldOutlined /> : <MenuFoldOutlined />}
                            onClick={toggle}
                        />
                    </Tooltip>
                    <Typography.Title level={4} className="fms-page-title">
                        {current ? t(current.labelKey) : ""}
                    </Typography.Title>
                    <div className="fms-header-right">
                        <SubscriptionBadge />
                        <AlertBell />
                        <Dropdown menu={themeMenu} trigger={["click"]}>
                            <Button type="text" aria-label={t("theme.label")} icon={THEME_ICONS[mode]} />
                        </Dropdown>
                        {import.meta.env.DEV && <Tag className="fms-env-tag">DEV</Tag>}
                        <UserMenu />
                    </div>
                </Header>
                <Content className="fms-content">
                    <SubscriptionGate>
                        <AlertBanner />
                        <Outlet />
                    </SubscriptionGate>
                </Content>
            </Layout>
        </Layout>
    );
}
