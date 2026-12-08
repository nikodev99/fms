import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, post, put } from "@/lib/api.ts";
import { invalidateFleet } from "@/lib/fleetQueries.ts";
import type {
    MaintenanceEvent, MaintenanceEventRequest, MaintenancePlan, MaintenancePlanRequest, RepairRow,
} from "./types";

export const maintenanceKeys = {
    plans: ["maintenance", "plans"] as const,
    events: ["maintenance", "events"] as const,
    repairs: ["maintenance", "repairs"] as const,
};

export function usePlans() {
    return useQuery({ queryKey: maintenanceKeys.plans, queryFn: () => api<MaintenancePlan[]>("/api/maintenance/plans") });
}

export function useEvents() {
    return useQuery({ queryKey: maintenanceKeys.events, queryFn: () => api<MaintenanceEvent[]>("/api/maintenance/events") });
}

export function useRepairs(enabled = true) {
    return useQuery({ queryKey: maintenanceKeys.repairs, queryFn: () => api<RepairRow[]>("/api/maintenance/repairs"), enabled });
}

export function useSavePlan() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ id, request }: { id: number | null; request: MaintenancePlanRequest }) =>
            id === null ? post<MaintenancePlan>("/api/maintenance/plans", request)
                : put<MaintenancePlan>(`/api/maintenance/plans/${id}`, request),
        onSuccess: () => invalidateFleet(client),
    });
}

export function useSaveEvent() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ id, request }: { id: number | null; request: MaintenanceEventRequest }) =>
            id === null ? post<MaintenanceEvent>("/api/maintenance/events", request)
                : put<MaintenanceEvent>(`/api/maintenance/events/${id}`, request),
        onSuccess: () => invalidateFleet(client),
    });
}

export function useCancelEvent() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ id, version, reason }: { id: number; version: number; reason: string }) =>
            post<MaintenanceEvent>(`/api/maintenance/events/${id}/cancel`, { version, reason }),
        onSuccess: () => invalidateFleet(client),
    });
}

/** Maintenance types of Settings (inactive ones too: an existing plan or intervention may use one). */
export function useMaintenanceTypes() {
    return useQuery({
        queryKey: ["settings", "list", "/api/maintenance-types"],
        queryFn: () => api<import("../settings/api").MaintenanceTypeItem[]>("/api/maintenance-types"),
        staleTime: 5 * 60_000,
    });
}
