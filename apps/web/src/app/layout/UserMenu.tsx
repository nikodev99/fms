import { Avatar, Button, Dropdown, Typography, type MenuProps } from "antd";
import { LogoutOutlined, SettingOutlined, UserOutlined, UsergroupAddOutlined } from "@ant-design/icons";
import { useNavigate } from "@tanstack/react-router";
import { useQueryClient } from "@tanstack/react-query";
import { logout, useSession, type Me } from "@/lib/session.ts";
import { useThemeMode, type ThemeMode } from "../theme";
import { THEME_ICONS } from "./themeIcons";
import { t } from "@/i18n/t.ts";

export function initials(name: string): string {
    return name.split(/\s+/).filter(Boolean).slice(0, 2).map((p) => p[0]!.toUpperCase()).join("");
}

function who(me: Me) {
    return (
        <div className="fms-user-who">
            <strong>{me.fullName}</strong>
            <span>{me.email}</span>
            <span>{me.organisation.name} · {t(`enum.Role.${me.role}`)}</span>
        </div>
    );
}

/** Items of the user menu; on a phone it also carries the theme (the header has no room for it). */
function useUserMenu(withTheme: boolean, showSettings: boolean): MenuProps | null {
    const { me } = useSession();
    const navigate = useNavigate();
    const queryClient = useQueryClient();
    const { mode, setMode } = useThemeMode();
    if (!me) return null;
    const items: MenuProps["items"] = [
        { key: "who", disabled: true, label: who(me) },
        { type: "divider" },
        // before the subscription (onboarding) only the sign-out makes sense
        ...(showSettings ? [
            { key: "profile", icon: <UserOutlined />, label: t("user.menu.profile") },
            ...(me.role === "OWNER" ? [{ key: "team", icon: <UsergroupAddOutlined />, label: t("nav.team") }] : []),
            { key: "settings", icon: <SettingOutlined />, label: t("user.menu.settings") },
        ] : []),
        ...(withTheme ? [{ type: "divider" as const }, {
            key: "theme", type: "group" as const, label: t("theme.label"),
            children: (["light", "dark", "system"] as const).map((m) => ({
                key: `theme:${m}`, icon: THEME_ICONS[m], label: <span>{t(`theme.${m}`)}{m === mode && " ✓"}</span>,
            })),
        }] : []),
        { type: "divider" },
        { key: "logout", icon: <LogoutOutlined />, label: t("auth.logout"), danger: true },
    ];
    const onClick: MenuProps["onClick"] = async ({ key }) => {
        if (key.startsWith("theme:")) {
            setMode(key.slice(6) as ThemeMode);
        } else if (key === "profile" || key === "team" || key === "settings") {
            void navigate({ to: `/${key}` });
        } else if (key === "logout") {
            await logout();
            queryClient.clear();
            void navigate({ to: "/connexion" });
        }
    };
    return { items, onClick };
}

/** Header (tablet and desktop): avatar and name. */
export function UserMenu({ showSettings = true }: { showSettings?: boolean }) {
    const { me } = useSession();
    const menu = useUserMenu(false, showSettings);
    if (!me || !menu) return null;
    return (
        <Dropdown menu={menu} trigger={["click"]} placement="bottomRight">
            <Button type="text" className="fms-user-button" aria-label={me.fullName}>
                <Avatar size={28} style={{ background: "#1d5bb8" }}>{initials(me.fullName)}</Avatar>
                <span className="fms-user-name">{me.fullName}</span>
            </Button>
        </Dropdown>
    );
}

/**
 * Sidebar, under Settings (phone): initials in a circle while the menu is folded, the full name and the role when it
 * is open. Opens the same menu, with the theme.
 */
export function SidebarUser({ collapsed, onNavigate }: { collapsed: boolean; onNavigate: () => void }) {
    const { me } = useSession();
    const menu = useUserMenu(true, true);
    if (!me || !menu) return null;
    const onClick: MenuProps["onClick"] = (info) => {
        if (!info.key.startsWith("theme:")) onNavigate();
        void menu.onClick?.(info);
    };
    return (
        <Dropdown menu={{ ...menu, onClick }} trigger={["click"]} placement="topLeft">
            <button type="button" className={`fms-sider-user${collapsed ? " is-collapsed" : ""}`} aria-label={me.fullName}>
                <Avatar size={32} className="fms-sider-user-avatar">{initials(me.fullName)}</Avatar>
                {!collapsed && (
                    <span className="fms-sider-user-text">
            <Typography.Text strong ellipsis>{me.fullName}</Typography.Text>
            <Typography.Text ellipsis>{t(`enum.Role.${me.role}`)}</Typography.Text>
          </span>
                )}
            </button>
        </Dropdown>
    );
}
