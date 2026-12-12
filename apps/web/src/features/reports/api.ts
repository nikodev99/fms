import { useQuery } from "@tanstack/react-query";
import { api } from "@/lib/api.ts";
import type { ComparisonReport, DriversReport, ForecastReport, LoanStatement, VehiclesReport } from "./types";

/** Standard reports: owner and accountant, each with its feature (the server answers 403 otherwise). */
export function useVehiclesReport(from: string, to: string, enabled: boolean) {
    return useQuery({
        queryKey: ["reports", "vehicles", from, to],
        queryFn: () => api<VehiclesReport>(`/api/reports/vehicles?from=${from}&to=${to}`),
        placeholderData: (previous) => previous,
        enabled,
    });
}

export function useDriversReport(from: string, to: string, enabled: boolean) {
    return useQuery({
        queryKey: ["reports", "drivers", from, to],
        queryFn: () => api<DriversReport>(`/api/reports/drivers?from=${from}&to=${to}`),
        placeholderData: (previous) => previous,
        enabled,
    });
}

export function useComparisonReport(month: string, enabled: boolean) {
    return useQuery({
        queryKey: ["reports", "comparison", month],
        queryFn: () => api<ComparisonReport>(`/api/reports/comparison?month=${month}`),
        placeholderData: (previous) => previous,
        enabled,
    });
}

export function useForecastReport(enabled: boolean) {
    return useQuery({ queryKey: ["reports", "forecast"], queryFn: () => api<ForecastReport>("/api/reports/forecast"), enabled });
}

export function useLoanStatement(loanId: number | null, enabled: boolean) {
    return useQuery({
        queryKey: ["reports", "loan", loanId],
        queryFn: () => api<LoanStatement>(`/api/reports/loans/${loanId}`),
        enabled: enabled && loanId !== null,
    });
}
