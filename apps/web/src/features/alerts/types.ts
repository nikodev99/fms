/** Mirrors the server's AppAlert. Texts are message keys with arguments, translated here like field errors. */
export interface AppAlert {
    key: string;
    severity: "CRITICAL" | "WARNING" | "INFO";
    kind: "SETUP" | "DOCUMENT" | "MAINTENANCE" | "PAYMENT" | "DAILY_POINT" | "CLOSING" | "FUND";
    /** Where it is fixed: "documents", "maintenance", "maintenance-events", "settings", "cash", "cash-closings", "funds". */
    route: string;
    titleKey: string;
    titleArgs: unknown[];
    detailKey: string;
    detailArgs: unknown[];
    vehicleId: number | null;
    driverId: number | null;
    date: string | null;
    canFix: boolean;
    /** Critical and the member can fix it: the application is blocked until it is handled. */
    blocking: boolean;
    outOfService: "VEHICLE" | "DRIVER" | null;
}

/** Where an alert is fixed: the page (path) and the link that opens it on the right tab or filter (href). */
export function fixLocation(alert: AppAlert): { path: string; href: string } {
    switch (alert.route) {
        case "settings":
            return { path: "/settings", href: "/settings?tab=operations" };
        case "documents":
            return { path: "/documents", href: "/documents?attention=true" };
        case "maintenance-events":
            return { path: "/maintenance", href: "/maintenance?tab=events" };
        case "cash-closings":
            return { path: "/cash", href: "/cash?tab=closings" };
        default:
            return { path: `/${alert.route}`, href: `/${alert.route}` };
    }
}

/**
 * Pages a blocked member may still open: those where the blocking alerts are fixed, plus vehicles and drivers (to put
 * one out of service by hand), as on the desktop.
 */
export function fixPaths(blocking: readonly AppAlert[]): Set<string> {
    const paths = new Set(blocking.map((a) => fixLocation(a).path));
    if (paths.size > 0) {
        paths.add("/vehicles");
        paths.add("/drivers");
    }
    return paths;
}

export function onFixPath(pathname: string, paths: Set<string>): boolean {
    return [...paths].some((p) => pathname === p || pathname.startsWith(`${p}/`));
}
