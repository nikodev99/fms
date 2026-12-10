/** Mirror of the server's TeamViews (account/api). */
import type { Me } from "@/lib/session.ts";

export type Role = Me["role"];
export const INVITABLE_ROLES = ["FLEET_MANAGER", "CASHIER", "ACCOUNTANT"] as const satisfies readonly Role[];

export interface Member {
    userId: number;
    fullName: string;
    email: string;
    phone: string | null;
    role: Role;
    status: "ACTIVE" | "DISABLED";
    lastLoginAt: string | null;
    /** The owner looking at the list. */
    self: boolean;
}

export interface Invitation {
    id: number;
    email: string;
    role: Role;
    invitedBy: string;
    createdAt: string;
    lastSentAt: string;
    expiresAt: string;
    expired: boolean;
}

export interface Team {
    members: Member[];
    invitations: Invitation[];
    /** Active members + open invitations, against the plan's "users" limit (null = unlimited). */
    seatsUsed: number;
    seatsMax: number | null;
    canInvite: boolean;
}

/** One line of the security trail; detail: the stored JSON (e-mail, role, devices…). */
export interface Activity {
    id: number;
    occurredAt: string;
    event: string;
    userId: number | null;
    userName: string | null;
    ipAddress: string | null;
    device: string | null;
    detail: string | null;
}

export const SECURITY_EVENTS = [
    "SIGNUP_VERIFIED", "LOGIN_SUCCEEDED", "LOGIN_FAILED", "ACCOUNT_LOCKED", "LOGIN_CODE_SENT", "LOGIN_CODE_FAILED",
    "LOGOUT", "SESSION_REUSE_DETECTED", "SESSION_IDLE_TIMEOUT", "PASSWORD_RESET_REQUESTED", "PASSWORD_RESET",
    "TWO_FACTOR_ENABLED", "TWO_FACTOR_DISABLED", "INVITATION_SENT", "INVITATION_CANCELLED", "INVITATION_ACCEPTED",
    "MEMBER_ROLE_CHANGED", "MEMBER_DISABLED", "MEMBER_ENABLED", "PROFILE_UPDATED", "PASSWORD_CHANGED",
    "EMAIL_CHANGE_REQUESTED", "EMAIL_CHANGED", "SESSION_SIGNED_OUT",
] as const;

/** What the invitation page shows. */
export interface InvitationLookup {
    email: string;
    role: Role;
    organisationName: string;
    invitedBy: string;
    expiresAt: string;
}
