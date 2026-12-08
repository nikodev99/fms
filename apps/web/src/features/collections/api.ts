import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, post, put } from "@/lib/api.ts";
import { invalidateTreasury } from "@/lib/fleetQueries.ts";
import type {
    AdjustmentRequest, Calendar, Collection, CollectionRequest, Collections, DailyPointDay, DriverAccount,
    DriverAccounts, LedgerMovement,
    PointDecision,
} from "./types";

export function useCollections(from: string, to: string, driverId?: number) {
    return useQuery({
        queryKey: ["collections", { from, to, driverId: driverId ?? null }],
        queryFn: () => api<Collections>(`/api/collections?from=${from}&to=${to}${driverId ? `&driverId=${driverId}` : ""}`),
        placeholderData: (previous) => previous,
    });
}

export function useSaveCollection() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ id, request }: { id: number | null; request: CollectionRequest }) =>
            id === null ? post<Collection>("/api/collections", request) : put<Collection>(`/api/collections/${id}`, request),
        onSuccess: () => invalidateTreasury(client),
    });
}

export function useCreditNote() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ id, reason }: { id: number; reason: string }) =>
            post<Collection>(`/api/collections/${id}/credit-note`, { reason }),
        onSuccess: () => invalidateTreasury(client),
    });
}

export function useDailyPoint(date: string) {
    return useQuery({
        queryKey: ["daily-points", date],
        queryFn: () => api<DailyPointDay>(`/api/daily-points?date=${date}`),
        placeholderData: (previous) => previous,
    });
}

export function useValidatePoint() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ date, decisions }: { date: string; decisions: PointDecision[] }) =>
            post<DailyPointDay>("/api/daily-points", { date, decisions }),
        onSuccess: () => invalidateTreasury(client),
    });
}

export function useCalendar(from: string, to: string) {
    return useQuery({
        queryKey: ["calendar", from, to],
        queryFn: () => api<Calendar>(`/api/collections/calendar?from=${from}&to=${to}`),
        placeholderData: (previous) => previous,
    });
}

export function useDriverAccounts() {
    return useQuery({ queryKey: ["driver-accounts"], queryFn: () => api<DriverAccounts>("/api/driver-accounts") });
}

export function useLedgerMovements(driverId: number | null) {
    return useQuery({
        queryKey: ["driver-accounts", "movements", driverId],
        queryFn: () => api<LedgerMovement[]>(`/api/driver-accounts/${driverId}/movements`),
        enabled: driverId !== null,
    });
}

export function useAdjust() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ driverId, request }: { driverId: number; request: AdjustmentRequest }) =>
            post<DriverAccount>(`/api/driver-accounts/${driverId}/adjustments`, request),
        onSuccess: () => invalidateTreasury(client),
    });
}
