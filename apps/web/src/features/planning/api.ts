import { useMutation, useQuery } from "@tanstack/react-query";
import { api, post } from "@/lib/api.ts";
import type { ExpansionVehicle, ExpansionView, FinancingOffer, FinancingView, ForecastView, VehiclesView } from "./types";

/** Premium planning: owner and accountant, each tab with its feature (the server answers 403 otherwise). */
export function useForecast(horizon: number, enabled: boolean) {
    return useQuery({
        queryKey: ["planning", "forecast", horizon],
        queryFn: () => api<ForecastView>(`/api/planning/forecast?horizon=${horizon}`),
        placeholderData: (previous) => previous,
        enabled,
    });
}

export function useVehicleEconomics(enabled: boolean) {
    return useQuery({ queryKey: ["planning", "vehicles"], queryFn: () => api<VehiclesView>("/api/planning/vehicles"),
        enabled });
}

export function useExpansion() {
    return useMutation({
        mutationFn: (body: { vehicles: ExpansionVehicle[]; horizon: number }) =>
            post<ExpansionView>("/api/planning/expansion", body),
    });
}

export function useFinancing() {
    return useMutation({
        mutationFn: (body: { offers: FinancingOffer[]; contribution: number | null }) =>
            post<FinancingView>("/api/planning/financing", body),
    });
}
