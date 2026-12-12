import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, post, put } from "@/lib/api.ts";
import type { Employee, EmployeeMember, EmployeeRequest } from "./types";

/** Owner and accountant (the payroll roles); the server answers 403 to the others. */
export function useEmployees(enabled = true) {
    return useQuery({ queryKey: ["employees"], queryFn: () => api<Employee[]>("/api/employees"), enabled });
}

export function useEmployeeMembers(enabled = true) {
    return useQuery({ queryKey: ["employees", "members"], queryFn: () => api<EmployeeMember[]>("/api/employees/members"), enabled });
}

export function useSaveEmployee() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ id, request }: { id: number | null; request: EmployeeRequest }) =>
            id === null ? post<Employee>("/api/employees", request) : put<Employee>(`/api/employees/${id}`, request),
        onSuccess: () => {
            void client.invalidateQueries({ queryKey: ["employees"] });
            void client.invalidateQueries({ queryKey: ["profile"] });
            void client.invalidateQueries({ queryKey: ["team"] });
        },
    });
}
