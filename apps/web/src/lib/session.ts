import { useSyncExternalStore } from "react";
import axios, { type AxiosResponse } from "axios";

/** GET /api/me and the `me` part of a sign-in (server AccountViews.MeView). */
export interface Me {
    userId: number;
    fullName: string;
    email: string;
    phone: string | null;
    role: "OWNER" | "FLEET_MANAGER" | "CASHIER" | "ACCOUNTANT";
    twoFactorEnabled: boolean;
    /** `currencyDigits`: decimals of the currency; API amounts are minor units (XAF: 0). */
    organisation: { id: number; name: string; currency: string; currencyDigits: number; timeZone: string };
}

export interface CodeChallenge {
    challengeId: string;
    maskedEmail: string;
    expiresAt: string;
    resendAt: string;
}

/** Answer of login, code check, sign-up verification and refresh (server AccountViews.SignInView). */
export interface SignInView {
    status: "AUTHENTICATED" | "CODE_REQUIRED";
    accessToken: string | null;
    accessTokenExpiresAt: string | null;
    me: Me | null;
    challenge: CodeChallenge | null;
}

interface SessionState {
    /** false until the first refresh attempt (page load) has answered */
    ready: boolean;
    me: Me | null;
}

/**
 * The access token lives in this module only (memory): never in localStorage, where any injected script could read
 * it. After a reload it is recovered from the HttpOnly refresh cookie (`restore`). Other tabs are told about sign-in
 * and sign-out through a BroadcastChannel.
 */
let accessToken: string | null = null;
let accessExpiresAt = 0;
let state: SessionState = { ready: false, me: null };
const listeners = new Set<() => void>();
let refreshing: Promise<boolean> | null = null;
let restoring: Promise<void> | null = null;

const channel: BroadcastChannel | null = typeof BroadcastChannel === "undefined" ? null : new BroadcastChannel("fms-auth");

function emit(next: SessionState) {
    state = next;
    listeners.forEach((l) => l());
}

export function getSession(): SessionState {
    return state;
}

export function useSession(): SessionState {
    return useSyncExternalStore(
        (listener) => {
            listeners.add(listener);
            return () => listeners.delete(listener);
        },
        () => state,
    );
}

export function currentAccessToken(): string | null {
    return accessToken;
}

/** True if the token is missing or expires within 30 s: better refresh before the call than after a 401. */
export function accessTokenStale(): boolean {
    return accessToken === null || Date.now() > accessExpiresAt - 30_000;
}

export function applySignIn(view: SignInView, broadcast = true): void {
    if (view.status !== "AUTHENTICATED" || !view.accessToken || !view.me) {
        return;
    }
    accessToken = view.accessToken;
    accessExpiresAt = view.accessTokenExpiresAt ? Date.parse(view.accessTokenExpiresAt) : Date.now() + 60_000;
    emit({ ready: true, me: view.me });
    if (broadcast) {
        channel?.postMessage({ type: "signed-in" });
    }
}

export function updateMe(me: Me): void {
    emit({ ...state, me });
}

export function clearSession(broadcast = true): void {
    accessToken = null;
    accessExpiresAt = 0;
    emit({ ready: true, me: null });
    if (broadcast) {
        channel?.postMessage({ type: "signed-out" });
    }
}

const delay = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

/**
 * Bare axios, not the `http` client of api.ts: its interceptors call refreshSession(), so going through them here
 * would loop. Every status resolves (validateStatus) and is read below; only a network failure throws.
 */
const authCall = axios.create({
    withCredentials: true,
    headers: { Accept: "application/json", "X-Requested-With": "fms-web" },
    validateStatus: () => true,
});

function callRefresh(): Promise<AxiosResponse<SignInView | { code?: string }>> {
    return authCall.post("/api/auth/refresh");
}

/**
 * Exchanges the refresh cookie for a new access token. One call at a time per tab (concurrent API calls share it).
 * `refresh_race` means another tab rotated the cookie a moment ago: wait, then retry once with the new cookie.
 * @returns true if signed in afterwards
 */
export function refreshSession(): Promise<boolean> {
    if (refreshing) {
        return refreshing;
    }
    refreshing = (async () => {
        try {
            for (let attempt = 0; attempt < 2; attempt++) {
                let response: AxiosResponse<SignInView | { code?: string }>;
                try {
                    response = await callRefresh();
                } catch {
                    return accessToken !== null; // network error: keep what we have, the next call will tell
                }
                if (response.status >= 200 && response.status < 300) {
                    applySignIn(response.data as SignInView, false);
                    return true;
                }
                const body: unknown = response.data;
                const code = body && typeof body === "object" ? (body as { code?: string }).code : undefined;
                if (code === "refresh_race" && attempt === 0) {
                    await delay(400);
                    continue;
                }
                clearSession(false);
                return false;
            }
            return false;
        } finally {
            refreshing = null;
        }
    })();
    return refreshing;
}

/** First call on page load: is there a session behind the cookie? Route guards await it. */
export function restoreSession(): Promise<void> {
    if (!restoring) {
        restoring = refreshSession().then(() => {
            if (!state.ready) {
                emit({ ready: true, me: state.me });
            }
        });
    }
    return restoring;
}

export async function logout(): Promise<void> {
    try {
        await authCall.post("/api/auth/logout");
    } catch {
        // offline: the session is cleared here anyway; the cookie dies at its expiry
    } finally {
        clearSession();
    }
}

channel?.addEventListener("message", (event: MessageEvent<{ type: string }>) => {
    if (event.data.type === "signed-out") {
        clearSession(false);
    } else if (event.data.type === "signed-in" && !state.me) {
        void refreshSession();
    }
});
