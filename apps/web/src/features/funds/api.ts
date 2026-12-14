import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, post, put } from "@/lib/api.ts";
import type { DayView, FundEntry, FundsOverview, FundsStatus, FundTransferRequest, GapLine } from "./types";

/** Owner and accountant; the funds are followed with fund_accounting (otherwise: history only). */
export function useFunds(month: string, enabled = true) {
    return useQuery({
        queryKey: ["funds", month],
        queryFn: () => api<FundsOverview>(`/api/funds?month=${encodeURIComponent(month)}`),
        placeholderData: (previous) => previous,
        enabled,
    });
}

/** Open, frozen or locked (menu and page); asked only without fund_accounting. */
export function useFundsStatus(enabled = true) {
    return useQuery({
        queryKey: ["funds", "status"],
        queryFn: () => api<FundsStatus>("/api/funds/status"),
        enabled,
        staleTime: 60_000,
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
/** The day's collections and where they go (Standard, owner and accountant). */
export function useFundDay(date: string, enabled = true) {
    return useQuery({
        queryKey: ["funds", "day", date],
        queryFn: () => api<DayView>(`/api/funds/day?date=${date}`),
        enabled,
    });
}

export function useFundGaps(from: string, to: string, enabled = true) {
    return useQuery({
        queryKey: ["funds", "gaps", from, to],
        queryFn: () => api<GapLine[]>(`/api/funds/gaps?from=${from}&to=${to}`),
        enabled,
    });
}

/** The categories a provision rule covers (its envelope created if needed). */
export const setRuleCategories = (ruleId: number, categoryIds: number[]) =>
    put<FundsOverview>(`/api/funds/rules/${ruleId}/categories`, { categoryIds });

export const useCoverCategory = () =>
    useFundMutation(({ categoryId, fundId }: { categoryId: number; fundId: number | null }) =>
        put<FundsOverview>(`/api/funds/cover/${categoryId}`, { fundId }));
