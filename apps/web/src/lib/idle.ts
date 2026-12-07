/**
 * Sign-out after inactivity (Settings › Security). Pure rules, tested without a browser; the hook useIdleLogout
 * applies them. Activity is shared between the tabs of the browser through localStorage, so working in one tab keeps
 * the others signed in.
 */

/** Activity is reported to the server at most this often (it only refuses a refresh after the delay + 2 min). */
export const REPORT_EVERY_MS = 60_000;

const ACTIVITY_KEY = "fms.lastActivity";
const REPORT_KEY = "fms.lastActivityReport";

export type IdlePhase = { kind: "active" } | { kind: "warning"; remainingMs: number } | { kind: "expired" };

/** Warning shown before the sign-out: one minute, or a fifth of a short delay. */
export function warningMs(timeoutMs: number): number {
    return Math.min(60_000, Math.floor(timeoutMs / 5));
}

export function idlePhase(now: number, lastActivity: number, timeoutMs: number): IdlePhase {
    const idle = now - lastActivity;
    if (idle >= timeoutMs) {
        return { kind: "expired" };
    }
    const remainingMs = timeoutMs - idle;
    return remainingMs <= warningMs(timeoutMs) ? { kind: "warning", remainingMs } : { kind: "active" };
}

/** True when a new report to the server is due (activity happened and the last report is old enough). */
export function reportDue(now: number, lastReport: number): boolean {
    return now - lastReport >= REPORT_EVERY_MS;
}

// ---------------------------------------------------------------- shared between tabs (best effort)

function read(key: string): number {
    try {
        const value = Number(window.localStorage.getItem(key));
        return Number.isFinite(value) ? value : 0;
    } catch {
        return 0;
    }
}

function write(key: string, value: number): void {
    try {
        window.localStorage.setItem(key, String(value));
    } catch {
        // private mode or storage blocked: this tab keeps its own clock
    }
}

export const sharedActivity = {
    last: () => read(ACTIVITY_KEY),
    touch: (now: number) => write(ACTIVITY_KEY, now),
    lastReport: () => read(REPORT_KEY),
    reported: (now: number) => write(REPORT_KEY, now),
};
