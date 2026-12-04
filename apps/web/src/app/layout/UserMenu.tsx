import { Avatar, Button, Dropdown, type MenuProps } from "antd";
import { LogoutOutlined, SettingOutlined } from "@ant-design/icons";
import { useNavigate } from "@tanstack/react-router";
import { useQueryClient } from "@tanstack/react-query";
import { logout, useSession } from "@/lib/session.ts";
import { t } from "@/i18n/t.ts";

function initials(name: string): string {
    return name.split(/\s+/).filter(Boolean).slice(0, 2).map((p) => p[0]!.toUpperCase()).join("");
}

export function UserMenu({ showSettings = true }: { showSettings?: boolean }) {
    const { me } = useSession();
    const navigate = useNavigate();
    const queryClient = useQueryClient();
    if (!me) {
        return null;
    }

    const items: MenuProps["items"] = [
        {
            key: "who",
            disabled: true,
            label: (
                <div className="fms-user-who">
                    <strong>{me.fullName}</strong>
                    <span>{me.email}</span>
                    <span>{me.organisation.name} · {t(`enum.Role.${me.role}`)}</span>
                </div>
            ),
        },
        { type: "divider" },
        ...(showSettings ? [{ key: "settings", icon: <SettingOutlined />, label: t("user.menu.settings") }] : []),
        { key: "logout", icon: <LogoutOutlined />, label: t("auth.logout"), danger: true },
    ];

    const onClick: MenuProps["onClick"] = async ({ key }) => {
        if (key === "settings") {
            void navigate({ to: "/settings" });
        } else if (key === "logout") {
            await logout();
            queryClient.clear();
            void navigate({ to: "/connexion" });
        }
    };

    return (
        <Dropdown menu={{ items, onClick }} trigger={["click"]} placement="bottomRight">
            <Button type="text" className="fms-user-button" aria-label={me.fullName}>
                <Avatar size={28} style={{ background: "#1d5bb8" }}>{initials(me.fullName)}</Avatar>
                <span className="fms-user-name">{me.fullName}</span>
            </Button>
        </Dropdown>
    );
}
