import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, post, put } from "@/lib/api.ts";
import type { Activity, Role } from "../team/types";

/** Mirror of the server's TeamViews.ProfileView. */
export interface Profile {
    userId: number;
    fullName: string;
    email: string;
    phone: string | null;
    role: Role;
    twoFactorEnabled: boolean;
    /** New address waiting for the click on the link sent to it. */
    pendingEmail: string | null;
    lastLoginAt: string | null;
    /** An employee record of the organisation is linked to him (he is paid a salary). */
    salaried: boolean;
}

/** A signed-in device; current: the one making the request. */
export interface DeviceSession {
    id: string;
    device: string;
    ipAddress: string | null;
    signedInAt: string;
    lastActivityAt: string | null;
    current: boolean;
}

const keys = { profile: ["profile"] as const, sessions: ["profile", "sessions"] as const, activity: ["profile", "activity"] as const };

export function useProfile() {
    return useQuery({ queryKey: keys.profile, queryFn: () => api<Profile>("/api/profile") });
}

export function useSessions() {
    return useQuery({ queryKey: keys.sessions, queryFn: () => api<DeviceSession[]>("/api/profile/sessions") });
}

export function useProfileActivity() {
    return useQuery({ queryKey: keys.activity, queryFn: () => api<Activity[]>("/api/profile/activity") });
}

function useProfileMutation<V, R>(fn: (v: V) => Promise<R>) {
    const client = useQueryClient();
    return useMutation({
        mutationFn: fn,
        onSuccess: (result) => {
            if (result && typeof result === "object" && "userId" in result) {
                client.setQueryData(keys.profile, result);
            }
            return client.invalidateQueries({ queryKey: ["profile"] });
        },
    });
}

export function useUpdateProfile() {
    return useProfileMutation((r: { fullName: string; phone: string }) => put<Profile>("/api/profile", r));
}

export function useChangePassword() {
    return useProfileMutation((r: { currentPassword: string; newPassword: string }) => post<void>("/api/profile/password", r));
}

export function useRequestEmailChange() {
    return useProfileMutation((r: { email: string; password: string }) => post<Profile>("/api/profile/email", r));
}

export function useCancelEmailChange() {
    return useProfileMutation(() => post<Profile>("/api/profile/email/cancel"));
}

export function useSignOutSession() {
    return useProfileMutation((id: string) => post<void>(`/api/profile/sessions/${encodeURIComponent(id)}/sign-out`));
}

export function useSignOutOthers() {
    return useProfileMutation(() => post<{ signedOut: number }>("/api/profile/sessions/sign-out-others"));
}

/** The link is single-use: React StrictMode (dev) runs effects twice, so the call is shared per token. */
const confirmations = new Map<string, Promise<void>>();
export function confirmEmailOnce(token: string): Promise<void> {
    let pending = confirmations.get(token);
    if (!pending) {
        pending = post<void>("/api/auth/email/confirm", { token });
        confirmations.set(token, pending);
    }
    return pending;
}
