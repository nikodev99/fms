import type { AppAlert } from "./types";

/**
 * Browser notifications while a FMS tab is open (decision of 07/12/2026, ADR SaaS-005): a system notification when an
 * alert appears that this browser has not shown yet. Opt-in per browser; nothing is sent by the server. Several open
 * tabs share what was shown (localStorage), so one alert gives one notification.
 */

const ENABLED_KEY = "fms.notifications";
const SEEN_PREFIX = "fms.alerts.seen.";
/** Beyond this, one summary notification instead of one per alert. */
export const GROUP_ABOVE = 3;

export type NotificationSupport = "unsupported" | "denied" | "default" | "granted";

export function support(): NotificationSupport {
    if (typeof window === "undefined" || !("Notification" in window)) {
        return "unsupported";
    }
    return Notification.permission;
}

export function enabled(): boolean {
    try {
        return window.localStorage.getItem(ENABLED_KEY) === "on" && support() === "granted";
    } catch {
        return false;
    }
}

export function setEnabled(on: boolean): void {
    try {
        window.localStorage.setItem(ENABLED_KEY, on ? "on" : "off");
    } catch {
        // storage blocked: notifications stay off
    }
}

/** Alerts worth a notification: critical and warnings not shown yet in this browser. */
export function unseen(alerts: readonly AppAlert[], seen: ReadonlySet<string>): AppAlert[] {
    return alerts.filter((a) => a.severity !== "INFO" && !seen.has(a.key));
}

/** Keys to remember: only the current alerts (a handled alert that comes back later is shown again). */
export function remember(alerts: readonly AppAlert[]): string[] {
    return alerts.map((a) => a.key);
}

export function readSeen(organisationId: number): Set<string> {
    try {
        const raw = window.localStorage.getItem(SEEN_PREFIX + organisationId);
        const keys: unknown = raw ? JSON.parse(raw) : [];
        return new Set(Array.isArray(keys) ? keys.filter((k): k is string => typeof k === "string") : []);
    } catch {
        return new Set();
    }
}

export function writeSeen(organisationId: number, keys: string[]): void {
    try {
        window.localStorage.setItem(SEEN_PREFIX + organisationId, JSON.stringify(keys));
    } catch {
        // storage blocked: the next check may notify again
    }
}

export interface PlannedNotification {
    title: string;
    body: string;
    tag: string;
    alert: AppAlert | null;
}

/**
 * What to show for the new alerts: one notification each, or a single summary above {@link GROUP_ABOVE}.
 * {@code text} translates an alert's title and detail.
 */
export function plan(fresh: readonly AppAlert[], text: (a: AppAlert) => { title: string; detail: string },
                     summary: (critical: number, total: number) => { title: string; body: string }): PlannedNotification[] {
    if (fresh.length === 0) {
        return [];
    }
    if (fresh.length > GROUP_ABOVE) {
        const critical = fresh.filter((a) => a.severity === "CRITICAL").length;
        const s = summary(critical, fresh.length);
        return [{ title: s.title, body: s.body, tag: "fms-alerts-summary", alert: null }];
    }
    return fresh.map((a) => {
        const { title, detail } = text(a);
        return { title, body: detail, tag: `fms-alert-${a.key}`, alert: a };
    });
}
