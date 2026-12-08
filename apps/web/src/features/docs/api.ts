import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, http, post, put } from "@/lib/api.ts";
import { invalidateFleet } from "@/lib/fleetQueries.ts";
import type { DocumentSubject, DocumentTypeItem } from "../settings/api";
import type { ComplianceRow, DocumentRequest, FleetDocument } from "./types";

export const documentKeys = {
    compliance: ["documents", "compliance"] as const,
    history: (subject: DocumentSubject, ownerId: number, typeId: number) => ["documents", "history", subject, ownerId, typeId] as const,
};

export function useCompliance() {
    return useQuery({ queryKey: documentKeys.compliance, queryFn: () => api<ComplianceRow[]>("/api/documents/compliance") });
}

export function useDocumentHistory(subject: DocumentSubject, ownerId: number, typeId: number, enabled: boolean) {
    return useQuery({
        queryKey: documentKeys.history(subject, ownerId, typeId),
        queryFn: () => api<FleetDocument[]>(`/api/documents?subject=${subject}&ownerId=${ownerId}&typeId=${typeId}`),
        enabled,
    });
}

export function useDocumentTypes() {
    return useQuery({
        queryKey: ["settings", "list", "/api/document-types"],
        queryFn: () => api<DocumentTypeItem[]>("/api/document-types"),
        staleTime: 5 * 60_000,
    });
}

export type DocumentAction = { kind: "create" } | { kind: "update"; id: number } | { kind: "renew"; id: number };

export function useSaveDocument() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ action, request }: { action: DocumentAction; request: DocumentRequest }) =>
            action.kind === "create" ? post<FleetDocument>("/api/documents", request)
                : action.kind === "update" ? put<FleetDocument>(`/api/documents/${action.id}`, request)
                    : post<FleetDocument>(`/api/documents/${action.id}/renew`, request),
        onSuccess: () => invalidateFleet(client),
    });
}

export function useDeleteDocument() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ id, version }: { id: number; version: number }) =>
            api<void>(`/api/documents/${id}?version=${version}`, { method: "DELETE" }),
        onSuccess: () => invalidateFleet(client),
    });
}

/** Sends one file as the raw body (the server checks the format on the bytes). */
export function useAttachFile() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: ({ documentId, file }: { documentId: number; file: File }) =>
            api<FleetDocument>(`/api/documents/${documentId}/files?name=${encodeURIComponent(file.name)}`, {
                method: "POST",
                data: file,
                headers: { "Content-Type": file.type || "application/octet-stream" },
            }),
        onSuccess: () => invalidateFleet(client),
    });
}

export function useDetachFile() {
    const client = useQueryClient();
    return useMutation({
        mutationFn: (fileId: number) => api<FleetDocument>(`/api/documents/files/${fileId}`, { method: "DELETE" }),
        onSuccess: () => invalidateFleet(client),
    });
}

/**
 * Opens a document's file in a new tab. The file is fetched with the access token (there is no public URL) and shown
 * from a temporary local address.
 */
export async function openFile(fileId: number, name: string): Promise<void> {
    const response = await http.get<Blob>(`/api/documents/files/${fileId}`, { responseType: "blob" });
    const url = URL.createObjectURL(response.data);
    const opened = window.open(url, "_blank", "noopener");
    if (!opened) {
        const a = document.createElement("a");
        a.href = url;
        a.download = name;
        a.click();
    }
    window.setTimeout(() => URL.revokeObjectURL(url), 60_000);
}
