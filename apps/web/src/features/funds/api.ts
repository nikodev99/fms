import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, post, put } from "@/lib/api.ts";
import type { FundEntry, FundsOverview, FundTransferRequest } from "./types";

/** Owner and accountant; the funds are followed with fund_accounting (otherwise: history only). */
export function useFunds(month: string, enabled = true) {
    return useQuery({
        queryKey: ["funds", month],
        queryFn: () => api<FundsOverview>(`/api/funds?month=${encodeURIComponent(month)}`),
        placeholderData: (previous) => previous,
        enabled,
    });
}

export function useFundEntries(fundId: number | null, from: string, to: string) {
    return useQuery({
        queryKey: ["funds", "entries", fundId, from, to],
        queryFn: () => api<FundEntry[]>(`/api/funds/${fundId}/entries?from=${from}&to=${to}`),
        enabled: fundId !== null,
    });
}

function useFundMutation<V>(fn: (v: V) => Promise<FundsOverview>) {
    const client = useQueryClient();
    return useMutation({ mutationFn: fn, onSuccess: () => client.invalidateQueries({ queryKey: ["funds"] }) });
}

export const useFundTransfer = () => useFundMutation((r: FundTransferRequest) => post<FundsOverview>("/api/funds/transfers", r));
export const useFundCategories = () =>
    useFundMutation(({ fundId, categoryIds }: { fundId: number; categoryIds: number[] }) =>
        put<FundsOverview>(`/api/funds/${fundId}/categories`, { categoryIds }));
