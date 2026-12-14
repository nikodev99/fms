import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, post, put } from "@/lib/api.ts";
import { invalidateTreasury } from "@/lib/fleetQueries.ts";
import type { TransactionCategoryItem } from "../settings/api";
import type {
    AccountRequest, Account, Accounts, CloseRequest, Closing, ClosingRow, Direction, PaymentRequest, Transaction,
    TransactionRequest, Transactions, Transfer, TransferRequest,
} from "./types";

export interface Period {
    from: string;
    to: string;
}

export interface TransactionFilters extends Period {
    accountId?: number;
    direction?: Direction;
    categoryId?: number;
    vehicleId?: number;
}

function query(params: Record<string, string | number | undefined>): string {
    const p = new URLSearchParams();
    Object.entries(params).forEach(([k, v]) => {
        if (v !== undefined && v !== "") p.set(k, String(v));
    });
    return p.toString();
}

export function useAccounts() {
    return useQuery({ queryKey: ["accounts"], queryFn: () => api<Accounts>("/api/accounts") });
}

export function useSaveAccount() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ id, request }: { id: number | null; request: AccountRequest }) =>
            id === null ? post<Account>("/api/accounts", request) : put<Account>(`/api/accounts/${id}`, request),
        onSuccess: () => invalidateTreasury(client),
    });
}

export function useTransactions(f: TransactionFilters) {
    return useQuery({
        queryKey: ["transactions", f],
        queryFn: () => api<Transactions>(`/api/transactions?${query({ ...f })}`),
        placeholderData: (previous) => previous,
    });
}

export function useCreateTransaction() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: (request: TransactionRequest) => post<Transaction>("/api/transactions", request),
        onSuccess: (_, request) => {
            invalidateTreasury(client);
            if (request.document) {
                // the document paid was renewed: its table and the alerts change
                void client.invalidateQueries({ queryKey: ["documents"] });
                void client.invalidateQueries({ queryKey: ["alerts"] });
            }
        },
    });
}

export function useReverseTransaction() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ id, reason }: { id: number; reason: string }) =>
            post<Transaction>(`/api/transactions/${id}/reverse`, { reason }),
        onSuccess: () => invalidateTreasury(client),
    });
}

export function useTransfers(p: Period) {
    return useQuery({
        queryKey: ["transfers", p],
        queryFn: () => api<Transfer[]>(`/api/transfers?${query({ ...p })}`),
        placeholderData: (previous) => previous,
    });
}

export function useCreateTransfer() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: (request: TransferRequest) => post<Transfer>("/api/transfers", request),
        onSuccess: () => invalidateTreasury(client),
    });
}

export function useReverseTransfer() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ id, reason }: { id: number; reason: string }) => post<Transfer>(`/api/transfers/${id}/reverse`, { reason }),
        onSuccess: () => invalidateTreasury(client),
    });
}

export function useClosingRows() {
    return useQuery({ queryKey: ["closings", "rows"], queryFn: () => api<ClosingRow[]>("/api/closings") });
}

export function useClosingHistory(accountId?: number) {
    return useQuery({
        queryKey: ["closings", "history", accountId ?? null],
        queryFn: () => api<Closing[]>(`/api/closings/history${accountId ? `?accountId=${accountId}` : ""}`),
    });
}

export function useClose() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: (request: CloseRequest) => post<Closing>("/api/closings", request),
        onSuccess: () => invalidateTreasury(client),
    });
}

export function useReopen() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ id, reason }: { id: number; reason: string }) => post<Closing>(`/api/closings/${id}/reopen`, { reason }),
        onSuccess: () => invalidateTreasury(client),
    });
}

/** Transaction categories of Settings (to pick a direct-entry category of the chosen direction). */
export function useTransactionCategories() {
    return useQuery({
        queryKey: ["settings", "list", "/api/transaction-categories"],
        queryFn: () => api<TransactionCategoryItem[]>("/api/transaction-categories"),
        staleTime: 5 * 60_000,
    });
}

export function usePayments(eventId: number | null) {
    return useQuery({
        queryKey: ["maintenance", "payments", eventId],
        queryFn: () => api<Transaction[]>(`/api/maintenance/events/${eventId}/payments`),
        enabled: eventId !== null,
    });
}

export function usePay() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ eventId, request }: { eventId: number; request: PaymentRequest }) =>
            post<Transaction>(`/api/maintenance/events/${eventId}/payments`, request),
        onSuccess: () => invalidateTreasury(client),
    });
}
