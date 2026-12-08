import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { invalidateFleet } from "@/lib/fleetQueries.ts";
import { api, post, put } from "@/lib/api.ts";
import type { Vehicle, VehicleCategory, VehicleRequest, VehicleStatus } from "./types";

export interface VehicleFilters {
    q?: string;
    status?: VehicleStatus;
}

const keys = {
    all: ["vehicles"] as const,
    list: (filters: VehicleFilters) => ["vehicles", "list", filters] as const,
    categories: ["vehicle-categories"] as const,
};

export function useVehicles(filters: VehicleFilters) {
    const params = new URLSearchParams();
    if (filters.q) params.set("q", filters.q);
    if (filters.status) params.set("status", filters.status);
    const query = params.toString();
    return useQuery({
        queryKey: keys.list(filters),
        queryFn: () => api<Vehicle[]>(`/api/vehicles${query ? `?${query}` : ""}`),
        placeholderData: (previous) => previous,
    });
}

/** All categories: the form needs inactive ones too, to display the category a vehicle already has. */
export function useVehicleCategories() {
    return useQuery({
        queryKey: keys.categories,
        queryFn: () => api<VehicleCategory[]>("/api/vehicle-categories"),
        staleTime: 5 * 60_000,
    });
}

export function useSaveVehicle() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ id, request }: { id: number | null; request: VehicleRequest }) =>
            id === null
                ? post<Vehicle>("/api/vehicles", request)
                : put<Vehicle>(`/api/vehicles/${id}`, request),
        onSuccess: async () => {
            await Promise.all([invalidateFleet(client), client.invalidateQueries({ queryKey: ["subscription"] })]);
        },
    });
}
