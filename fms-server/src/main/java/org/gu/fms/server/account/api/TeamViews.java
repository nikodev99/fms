package org.gu.fms.server.account.api;

import org.gu.fms.server.account.DeviceNames;
import org.gu.fms.server.account.Role;
import org.gu.fms.server.account.SecurityEventEntity;

import java.time.Instant;
import java.util.List;

/** Views and requests of the team (owner), the invitation page and the profile. */
public final class TeamViews {

    private TeamViews() {
    }

    /**
     * @param seatsUsed  active members + open invitations
     * @param seatsMax   plan's "users" limit; null = unlimited
     * @param canInvite  one more seat fits the plan
     */
    public record TeamView(List<MemberView> members, List<InvitationView> invitations, long seatsUsed, Long seatsMax,
                           boolean canInvite) {
    }

    /** @param status ACTIVE or DISABLED */
    public record MemberView(long userId, String fullName, String email, String phone, Role role, String status,
                             Instant lastLoginAt, boolean self) {
    }

    public record InvitationView(long id, String email, Role role, String invitedBy, Instant createdAt,
                                 Instant lastSentAt, Instant expiresAt, boolean expired) {
    }

    /** One line of the security trail; {@code detail} is the stored JSON (e-mail, role, devices…). */
    public record ActivityView(long id, Instant occurredAt, String event, Long userId, String userName,
                               String ipAddress, String device, String detail) {
    }

    public static ActivityView activity(SecurityEventEntity e, String userName) {
        return new ActivityView(e.getId(), e.getOccurredAt(), e.getEvent(), e.getUserId(), userName,
                e.getIpAddress(), e.getUserAgent() == null ? null : DeviceNames.describe(e.getUserAgent()),
                e.getDetail());
    }

    /** What the invitation page shows. */
    public record InvitationLookup(String email, Role role, String organisationName, String invitedBy,
                                   Instant expiresAt) {
    }

    /** @param pendingEmail new address waiting for the click on the link sent to it */
    /** {@code salaried}: an employee record is linked to this member (his salary is read in Payroll). */
    public record ProfileView(long userId, String fullName, String email, String phone, Role role,
                              boolean twoFactorEnabled, String pendingEmail, Instant lastLoginAt, boolean salaried) {
    }

    /** A signed-in device; {@code current}: the one making the request. */
    public record SessionView(String id, String device, String ipAddress, Instant signedInAt, Instant lastActivityAt,
                              boolean current) {
    }

    public record InviteRequest(String email, Role role) {
    }

    public record RoleRequest(Role role) {
    }

    public record AcceptInvitationRequest(String token, String fullName, String phone, String password) {
    }

    public record ProfileRequest(String fullName, String phone) {
    }

    public record PasswordChangeRequest(String currentPassword, String newPassword) {
    }

    public record EmailChangeRequest(String email, String password) {
    }
}
