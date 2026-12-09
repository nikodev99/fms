import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, post, put } from "@/lib/api.ts";
import { invalidateTreasury } from "@/lib/fleetQueries.ts";
import type { Transaction } from "../treasury/types";
import type { AdvanceRequest, Payroll, Payslip, PayslipRequest, SalaryPaymentRequest } from "./types";

export function usePayroll(period: string, enabled = true) {
    return useQuery({
        queryKey: ["payroll", period],
        queryFn: () => api<Payroll>(`/api/payroll?period=${encodeURIComponent(period)}`),
        placeholderData: (previous) => previous,
        enabled,
    });
}

export function fetchPayslip(id: number): Promise<Payslip> {
    return api<Payslip>(`/api/payroll/${id}`);
}

function usePayrollMutation<V, R>(fn: (v: V) => Promise<R>) {
    const client = useQueryClient();
    return useMutation({ mutationFn: fn, onSuccess: () => invalidateTreasury(client) });
}

export const usePreparePayroll = () => usePayrollMutation((period: string) => post<Payroll>("/api/payroll/prepare", { period }));
export const useRecomputePayroll = () => usePayrollMutation((period: string) => post<Payroll>("/api/payroll/recompute", { period }));
export const useSavePayslip = () =>
    usePayrollMutation(({ id, request }: { id: number; request: PayslipRequest }) => put<Payslip>(`/api/payroll/${id}`, request));
export const useRecomputePayslip = () => usePayrollMutation((id: number) => post<Payslip>(`/api/payroll/${id}/recompute`, {}));
export const useValidatePayslip = () => usePayrollMutation((id: number) => post<Payslip>(`/api/payroll/${id}/validate`, {}));
export const usePayPayslip = () =>
    usePayrollMutation(({ id, request }: { id: number; request: SalaryPaymentRequest }) =>
        post<Payslip>(`/api/payroll/${id}/pay`, request));
export const useReverseSalaryPayment = () =>
    usePayrollMutation(({ id, reason }: { id: number; reason: string }) =>
        post<Payslip>(`/api/payroll/${id}/reverse-payment`, { reason }));
export const useCancelPayslip = () =>
    usePayrollMutation(({ id, reason }: { id: number; reason: string }) => post<Payslip>(`/api/payroll/${id}/cancel`, { reason }));

export function useAdvances() {
    return useQuery({ queryKey: ["advances"], queryFn: () => api<Transaction[]>("/api/advances") });
}

export const useGrantAdvance = () => usePayrollMutation((request: AdvanceRequest) => post<Transaction>("/api/advances", request));
export const useRepayAdvance = () =>
    usePayrollMutation((request: AdvanceRequest) => post<Transaction>("/api/advances/repayments", request));
