import type { ReactNode } from "react";
import { DesktopOutlined, MoonOutlined, SunOutlined } from "@ant-design/icons";
import type { ThemeMode } from "../theme";

export const THEME_ICONS: Record<ThemeMode, ReactNode> = {
    light: <SunOutlined />,
    dark: <MoonOutlined />,
    system: <DesktopOutlined />,
};
