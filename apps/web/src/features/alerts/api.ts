import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, post } from "@/lib/api.ts";
import { invalidateFleet } from "@/lib/fleetQueries.ts";
import type { AppAlert } from "./types";
import { t } from "@/i18n/t.ts";

export const alertKeys = { all: ["alerts"] as const };

/** Checked every 5 minutes, also in a background tab (browser notifications), and when the tab comes back. */
export const ALERT_REFRESH_MS = 5 * 60_000;

export function useAlerts(enabled = true) {
    return useQuery({
        queryKey: alertKeys.all,
        queryFn: () => api<AppAlert[]>("/api/alerts"),
        enabled,
        refetchInterval: ALERT_REFRESH_MS,
        refetchIntervalInBackground: true,
        refetchOnWindowFocus: true,
        staleTime: 30_000,
    });
}

export function useOutOfService() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: (key: string) => post<{ name: string; alerts: AppAlert[] }>("/api/alerts/out-of-service", { key }),
        onSuccess: async (result) => {
            client.setQueryData(alertKeys.all, result.alerts);
            await invalidateFleet(client);
        },
    });
}

export function alertTitle(a: AppAlert): string {
    return t(a.titleKey, ...a.titleArgs);
}

export function alertDetail(a: AppAlert): string {
    return t(a.detailKey, ...a.detailArgs);
}
