import { Button, Dropdown, Layout, Menu, Tag, Tooltip, Typography, type MenuProps } from "antd";
import { LockOutlined, MenuFoldOutlined, MenuUnfoldOutlined } from "@ant-design/icons";
import { Link, Outlet, useRouter, useRouterState } from "@tanstack/react-router";
import { NAV_ITEMS, SECTIONS, navItemFor, visibleItems, type NavItem } from "../navigation";
import { useSidebarCollapse } from "../useSidebarCollapse";
import { useThemeMode, type ThemeMode } from "../theme";
import { SubscriptionBadge } from "./SubscriptionBadge";
import { SidebarUser, UserMenu } from "./UserMenu";
import { THEME_ICONS } from "./themeIcons";
import { SubscriptionGate } from "../SubscriptionGate";
import { useRequireSession } from "../useRequireSession";
import { t } from "@/i18n/t";
import { Logo } from "./Logo";
import { IdleWarning } from "./IdleWarning";
import { useSession } from "@/lib/session";
import { AlertBanner, AlertBell, AlertGate } from "@/features/alerts/AlertCenter";
import { useFundsLocked } from "@/features/funds/useFundsLocked";
import { lowestPlan } from "@/features/settings/access";

const { Sider, Header, Content } = Layout;

/** {@code lockedIn}: the plan that unlocks the entry (shown greyed with a lock, not clickable); null = open. */
function toMenuItem(item: NavItem, lockedIn: string | null = null): NonNullable<MenuProps["items"]>[number] {
    if (lockedIn === null) {
        return { key: item.id, icon: item.icon, label: t(item.labelKey) };
    }
    return {
        key: item.id, icon: item.icon, disabled: true, title: t("nav.locked", lockedIn),
        label: (
            <Tooltip title={t("nav.locked", lockedIn)} placement="right">
                <span className="fms-nav-locked">{t(item.labelKey)} <LockOutlined /></span>
            </Tooltip>
        ),
    };
}

/** Sidebar widths (px), expanded and collapsed to icons; the main area is offset by the same amount. */
const SIDER_WIDTH = 232;
const SIDER_COLLAPSED = 64;

export function AppShell() {
    useRequireSession();
    const { me } = useSession();
    const router = useRouter();
    const pathname = useRouterState({ select: (s) => s.location.pathname });
    const current = navItemFor(pathname);
    const { collapsed, narrow, toggle, close, onBreakpoint } = useSidebarCollapse();
    const items = visibleItems(me?.role);
    // Envelopes in Basic: locked when never used under Standard, open (frozen) otherwise
    const funds = useFundsLocked();
    const lockOf = (item: NavItem) => (item.id === "funds" && funds.locked ? lowestPlan(funds.availableIn) : null);
    const { mode, setMode } = useThemeMode();

    const mainItems: MenuProps["items"] = SECTIONS.map((section) => ({
        type: "group" as const,
        key: section,
        label: collapsed ? null : t(section),
        children: items.filter((i) => i.section === section).map((i) => toMenuItem(i, lockOf(i))),
    }));
    const footerItems: MenuProps["items"] = items.filter((i) => i.section === "footer").map((i) => toMenuItem(i));
    // on a narrow window the open menu lies over the page: a choice folds it
    const overlay = narrow && !collapsed;

    const go: MenuProps["onClick"] = ({ key }) => {
        const target = NAV_ITEMS.find((i) => i.id === key);
        if (target && target.path !== pathname) {
            router.history.push(target.path);
        }
        if (narrow) close();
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
                    <Link to="/" className="fms-logo-link" aria-label={t("nav.dashboard")} onClick={() => narrow && close()}>
                        <Logo collapsed={collapsed} />
                    </Link>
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
                    <SidebarUser collapsed={collapsed} onNavigate={() => narrow && close()} />
                </div>
            </Sider>
            {overlay && <div className="fms-sider-backdrop" onClick={close} aria-hidden />}

            {/* The sidebar is fixed (out of the flow): the page keeps its width free with this margin. */}
            <Layout className="fms-main" style={{ marginInlineStart: collapsed || narrow ? SIDER_COLLAPSED : SIDER_WIDTH }}>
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
                    {/* on a phone the theme and the user menu move to the sidebar (SidebarUser) */}
                    <div className="fms-header-right">
                        <span className="fms-header-wide"><SubscriptionBadge /></span>
                        <AlertBell />
                        <span className="fms-header-wide">
              <Dropdown menu={themeMenu} trigger={["click"]}>
                <Button type="text" aria-label={t("theme.label")} icon={THEME_ICONS[mode]} />
              </Dropdown>
            </span>
                        {import.meta.env.DEV && <Tag className="fms-env-tag fms-header-wide">DEV</Tag>}
                        <span className="fms-header-wide"><UserMenu /></span>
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
