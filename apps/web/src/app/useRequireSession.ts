import { useEffect } from "react";
import { useNavigate, useRouterState } from "@tanstack/react-router";
import {signOutReason, useSession} from "../lib/session";

/**
 * Signed-in layouts: if the session ends while the page is open (logout in another tab, refresh refused), go to the
 * sign-in page and come back here afterward. The route guard covers the first load.
 */
export function useRequireSession(): void {
    const { ready, me } = useSession();
    const navigate = useNavigate();
    const href = useRouterState({ select: (s) => s.location.href });
    useEffect(() => {
        if (ready && !me) {
            void navigate({ to: "/connexion", search: { redirect: href, reason: signOutReason() ?? undefined }, replace: true });
        }
    }, [ready, me, navigate, href]);
}
