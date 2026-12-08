import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, post, put } from "@/lib/api.ts";
import type { Assignment, AssignmentRequest, Driver, DriverRequest, DriverStatus } from "./types";

export interface DriverFilters {
    q?: string;
    status?: DriverStatus;
}

export const driverKeys = {
    all: ["drivers"] as const,
    list: (filters: DriverFilters) => ["drivers", "list", filters] as const,
    assignments: (filter: { driverId?: number; vehicleId?: number }) => ["assignments", filter] as const,
};

/** Everything a change of a driver, an assignment, a vehicle or a document can affect on screen. */
export async function invalidateFleet(client: ReturnType<typeof useQueryClient>) {
    await Promise.all([
        client.invalidateQueries({ queryKey: ["drivers"] }),
        client.invalidateQueries({ queryKey: ["assignments"] }),
        client.invalidateQueries({ queryKey: ["vehicles"] }),
        client.invalidateQueries({ queryKey: ["documents"] }),
        client.invalidateQueries({ queryKey: ["maintenance"] }),
        client.invalidateQueries({ queryKey: ["alerts"] }),
    ]);
}

export function useDrivers(filters: DriverFilters = {}) {
    const params = new URLSearchParams();
    if (filters.q) params.set("q", filters.q);
    if (filters.status) params.set("status", filters.status);
    const query = params.toString();
    return useQuery({
        queryKey: driverKeys.list(filters),
        queryFn: () => api<Driver[]>(`/api/drivers${query ? `?${query}` : ""}`),
        placeholderData: (previous) => previous,
    });
}

export function useSaveDriver() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ id, request }: { id: number | null; request: DriverRequest }) =>
            id === null ? post<Driver>("/api/drivers", request) : put<Driver>(`/api/drivers/${id}`, request),
        onSuccess: () => invalidateFleet(client),
    });
}

export function useAssignments(filter: { driverId?: number; vehicleId?: number }, enabled = true) {
    const params = new URLSearchParams();
    if (filter.driverId) params.set("driverId", String(filter.driverId));
    if (filter.vehicleId) params.set("vehicleId", String(filter.vehicleId));
    const query = params.toString();
    return useQuery({
        queryKey: driverKeys.assignments(filter),
        queryFn: () => api<Assignment[]>(`/api/assignments${query ? `?${query}` : ""}`),
        enabled,
    });
}

export function useSaveAssignment() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ id, request }: { id: number | null; request: AssignmentRequest }) =>
            id === null ? post<Assignment>("/api/assignments", request) : put<Assignment>(`/api/assignments/${id}`, request),
        onSuccess: () => invalidateFleet(client),
    });
}
