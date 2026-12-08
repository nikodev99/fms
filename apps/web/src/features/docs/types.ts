import type { DocumentSubject } from "../settings/api";

/** Mirrors the server's DocumentView and ComplianceRowView. */
export const DOCUMENT_STATUSES = ["EXPIRED", "MISSING", "EXPIRING", "VALID"] as const;
export type DocumentStatus = (typeof DOCUMENT_STATUSES)[number];

export interface DocumentFile {
    id: number;
    name: string;
    contentType: string;
    size: number;
    addedAt: string;
}

export interface FleetDocument {
    id: number;
    version: number;
    typeId: number;
    typeName: string;
    subject: DocumentSubject;
    ownerId: number;
    ownerLabel: string;
    number: string | null;
    issuer: string | null;
    issuedOn: string | null;
    expiresOn: string | null;
    replacesId: number | null;
    current: boolean;
    notes: string | null;
    files: DocumentFile[];
    createdAt: string;
}

export interface ComplianceRow {
    key: string;
    subject: DocumentSubject;
    ownerId: number;
    ownerLabel: string;
    ownerInService: boolean;
    vehicleIds: number[];
    vehicleLabel: string;
    typeId: number;
    typeName: string;
    mandatory: boolean;
    document: FleetDocument | null;
    status: DocumentStatus;
    daysLeft: number | null;
}

export interface DocumentRequest {
    version?: number;
    typeId: number;
    subject: DocumentSubject;
    ownerId: number;
    number: string | null;
    issuer: string | null;
    issuedOn: string | null;
    expiresOn: string | null;
    notes: string | null;
}

export const DOCUMENT_STATUS_COLORS: Record<DocumentStatus, string> = {
    EXPIRED: "red",
    MISSING: "volcano",
    EXPIRING: "gold",
    VALID: "green",
};

/** Accepted attachments (checked again on the bytes by the server), 10 MB at most. */
export const ACCEPTED_FILES = "application/pdf,image/png,image/jpeg";
export const MAX_FILE_BYTES = 10 * 1024 * 1024;
