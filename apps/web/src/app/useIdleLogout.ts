import { useCallback, useEffect, useRef, useState } from "react";
import { idlePhase, reportDue, sharedActivity, type IdlePhase } from "../lib/idle";
import { logout, reportActivity } from "../lib/session";

const EVENTS = ["pointerdown", "pointermove", "keydown", "wheel", "touchstart", "scroll"] as const;

/**
 * Signs out after `timeoutMinutes` without activity (mouse, keyboard, touch, scroll) in any tab of the browser,
 * with a warning before. While the user works, the server is told at most once a minute, so it keeps accepting the
 * session's refreshes; a tab left asleep cannot outlive the delay even if this script did not run.
 */
export function useIdleLogout(timeoutMinutes: number) {
    const timeoutMs = Math.max(1, timeoutMinutes) * 60_000;
    const last = useRef(Date.now());
    const [phase, setPhase] = useState<IdlePhase>({ kind: "active" });
    const signingOut = useRef(false);

    const activity = useCallback((force = false) => {
        const now = Date.now();
        if (!force && now - last.current < 1_000) {
            return;
        }
        last.current = now;
        sharedActivity.touch(now);
        if (force || reportDue(now, sharedActivity.lastReport())) {
            sharedActivity.reported(now);
            void reportActivity();
        }
    }, []);

    useEffect(() => {
        const onActivity = () => activity();
        EVENTS.forEach((e) => window.addEventListener(e, onActivity, { passive: true, capture: true }));
        return () => EVENTS.forEach((e) => window.removeEventListener(e, onActivity, { capture: true }));
    }, [activity]);

    useEffect(() => {
        const tick = () => {
            const lastActivity = Math.max(last.current, sharedActivity.last());
            const next = idlePhase(Date.now(), lastActivity, timeoutMs);
            if (next.kind === "expired") {
                if (!signingOut.current) {
                    signingOut.current = true;
                    void logout("idle");
                }
                return;
            }
            setPhase((current) => (current.kind === next.kind && next.kind === "active" ? current : next));
        };
        tick();
        const timer = window.setInterval(tick, 1_000);
        // Back from sleep or from another tab: check at once, not at the next tick.
        document.addEventListener("visibilitychange", tick);
        return () => {
            window.clearInterval(timer);
            document.removeEventListener("visibilitychange", tick);
        };
    }, [timeoutMs]);

    return {
        phase,
        /** "Stay signed in": counts as activity and is reported to the server at once. */
        stay: () => activity(true),
        signOutNow: () => void logout(),
    };
}
