import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, post, put } from "@/lib/api.ts";
import { invalidateTreasury } from "@/lib/fleetQueries.ts";
import type { Loan, LoanRequest, Loans, SchedulePreview } from "./types";

export function useLoans() {
    return useQuery({ queryKey: ["loans"], queryFn: () => api<Loans>("/api/loans") });
}

export function useLoan(id: number | null) {
    return useQuery({ queryKey: ["loans", id], queryFn: () => api<Loan>(`/api/loans/${id}`), enabled: id !== null });
}

/** Schedule of the terms being typed; nothing is recorded. */
export function previewSchedule(request: LoanRequest): Promise<SchedulePreview> {
    return post<SchedulePreview>("/api/loans/preview", request);
}

function useLoanMutation<V>(fn: (v: V) => Promise<Loan>) {
    const client = useQueryClient();
    return useMutation({ mutationFn: fn, onSuccess: () => invalidateTreasury(client) });
}

export const useSaveLoan = () =>
    useLoanMutation(({ id, request }: { id: number | null; request: LoanRequest }) =>
        id === null ? post<Loan>("/api/loans", request) : put<Loan>(`/api/loans/${id}`, request));
export const usePayInstalment = () =>
    useLoanMutation(({ instalmentId, request }: { instalmentId: number; request: { accountId: number | null; date: string | null; reference: string | null; fromOwner?: boolean } }) =>
        post<Loan>(`/api/loans/instalments/${instalmentId}/pay`, request));
export const useReverseInstalment = () =>
    useLoanMutation(({ instalmentId, reason }: { instalmentId: number; reason: string }) =>
        post<Loan>(`/api/loans/instalments/${instalmentId}/reverse`, { reason }));
export const useCancelLoan = () =>
    useLoanMutation(({ id, reason }: { id: number; reason: string }) => post<Loan>(`/api/loans/${id}/cancel`, { reason }));
export const useSettleBeforeStart = () =>
    useLoanMutation(({ id, upToSeq }: { id: number; upToSeq: number }) =>
        post<Loan>(`/api/loans/${id}/settle-before-start`, { upToSeq }));
export const useUndoSettlements = () =>
    useLoanMutation(({ id, reason }: { id: number; reason: string }) => post<Loan>(`/api/loans/${id}/undo-settlements`, { reason }));
