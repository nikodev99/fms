import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { ConfigProvider, App as AntApp, theme as antdTheme, type ThemeConfig } from "antd";
import frFR from "antd/locale/fr_FR";
import dayjs from "dayjs";
import "dayjs/locale/fr";

dayjs.locale("fr");

export type ThemeMode = "light" | "dark" | "system";

/** Palette of the desktop (fms.css) so the product looks the same on every surface. */
export const palette = {
    primary: "#1d5bb8",
    bgLight: "#f4f6f9",
    bgDark: "#11151c",
    sidebar: "#0f2a4a",
    sidebarBorder: "#0b2240",
    sidebarText: "#bccadd",
    sidebarSection: "#6f88a8",
    sidebarHover: "#163659",
    sidebarActive: "#1e4775",
    success: "#12805c",
    warning: "#b54708",
    danger: "#c8321f",
} as const;

const STORAGE_KEY = "fms.theme";

interface ThemeModeValue {
    mode: ThemeMode;
    dark: boolean;
    setMode: (mode: ThemeMode) => void;
}

const ThemeModeContext = createContext<ThemeModeValue | null>(null);

function readStoredMode(): ThemeMode {
    try {
        const value = localStorage.getItem(STORAGE_KEY);
        return value === "light" || value === "dark" || value === "system" ? value : "system";
    } catch {
        return "system";
    }
}

function useSystemDark(): boolean {
    const query = "(prefers-color-scheme: dark)";
    const [dark, setDark] = useState(() => window.matchMedia(query).matches);
    useEffect(() => {
        const media = window.matchMedia(query);
        const listener = (e: MediaQueryListEvent) => setDark(e.matches);
        media.addEventListener("change", listener);
        return () => media.removeEventListener("change", listener);
    }, []);
    return dark;
}

/** Light / dark / system, remembered per browser — same three modes as the desktop. */
export function ThemeProvider({ children }: { children: ReactNode }) {
    const [mode, setModeState] = useState<ThemeMode>(readStoredMode);
    const systemDark = useSystemDark();
    const dark = mode === "dark" || (mode === "system" && systemDark);

    const setMode = (next: ThemeMode) => {
        setModeState(next);
        try {
            localStorage.setItem(STORAGE_KEY, next);
        } catch {
            // storage unavailable: the choice lasts for this session only
        }
    };

    useEffect(() => {
        document.documentElement.dataset["theme"] = dark ? "dark" : "light";
        document.documentElement.style.colorScheme = dark ? "dark" : "light";
    }, [dark]);

    const config = useMemo<ThemeConfig>(
        () => ({
            algorithm: dark ? antdTheme.darkAlgorithm : antdTheme.defaultAlgorithm,
            token: {
                colorPrimary: palette.primary,
                colorSuccess: palette.success,
                colorWarning: palette.warning,
                colorError: palette.danger,
                borderRadius: 6,
                fontFamily:
                    '"IBM Plex Sans", "Segoe UI", system-ui, -apple-system, Roboto, "Helvetica Neue", Arial, sans-serif',
            },
            components: {
                Layout: {
                    siderBg: palette.sidebar,
                    bodyBg: dark ? palette.bgDark : palette.bgLight,
                    headerBg: dark ? "#171c25" : "#ffffff",
                    headerPadding: "0 20px",
                    headerHeight: 56,
                },
                Menu: {
                    darkItemBg: palette.sidebar,
                    darkSubMenuItemBg: palette.sidebar,
                    darkItemColor: palette.sidebarText,
                    darkItemHoverBg: palette.sidebarHover,
                    darkItemSelectedBg: palette.sidebarActive,
                    darkItemSelectedColor: "#ffffff",
                    itemBorderRadius: 6,
                },
            },
        }),
        [dark],
    );

    const value = useMemo(() => ({ mode, dark, setMode }), [mode, dark]);

    return (
        <ThemeModeContext.Provider value={value}>
            <ConfigProvider theme={config} locale={frFR}>
                <AntApp>{children}</AntApp>
            </ConfigProvider>
        </ThemeModeContext.Provider>
    );
}

export function useThemeMode(): ThemeModeValue {
    const value = useContext(ThemeModeContext);
    if (!value) {
        throw new Error("useThemeMode must be used inside ThemeProvider");
    }
    return value;
}
