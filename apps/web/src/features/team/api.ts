import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, post, put } from "@/lib/api.ts";
import type { Activity, Invitation, Member, Role, Team } from "./types";

const keys = { team: ["team"] as const, activity: (userId: number | null) => ["team", "activity", userId] as const };

/** Owner only (the server answers 403 to the others). */
export function useTeam() {
    return useQuery({ queryKey: keys.team, queryFn: () => api<Team>("/api/team") });
}

export function useTeamActivity(userId: number | null) {
    return useQuery({
        queryKey: keys.activity(userId),
        queryFn: () => api<Activity[]>(`/api/team/activity${userId === null ? "" : `?userId=${userId}`}`),
    });
}

function useTeamMutation<V, R>(fn: (v: V) => Promise<R>) {
    const client = useQueryClient();
    return useMutation({ mutationFn: fn, onSuccess: () => client.invalidateQueries({ queryKey: keys.team }) });
}

export function useInvite() {
    return useTeamMutation((r: { email: string; role: Role }) => post<Invitation>("/api/team/invitations", r));
}

export function useResendInvitation() {
    return useTeamMutation((id: number) => post<Invitation>(`/api/team/invitations/${id}/resend`));
}

export function useCancelInvitation() {
    return useTeamMutation((id: number) => post<void>(`/api/team/invitations/${id}/cancel`));
}

export function useChangeRole() {
    return useTeamMutation(({ userId, role }: { userId: number; role: Role }) =>
        put<Member>(`/api/team/members/${userId}/role`, { role }));
}

export function useSetMemberActive() {
    return useTeamMutation(({ userId, active }: { userId: number; active: boolean }) =>
        post<Member>(`/api/team/members/${userId}/${active ? "enable" : "disable"}`));
}
