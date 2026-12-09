import { useQuery } from "@tanstack/react-query";
import { api } from "@/lib/api.ts";
import type { Dashboard } from "./types";

/** @param month yyyy-MM, or null for "since the start date" */
export function useDashboard(month: string | null) {
    return useQuery({
        queryKey: ["dashboard", month],
        queryFn: () => api<Dashboard>(`/api/dashboard${month ? `?month=${month}` : ""}`),
        placeholderData: (previous) => previous,
        refetchInterval: 5 * 60_000,
    });
}
