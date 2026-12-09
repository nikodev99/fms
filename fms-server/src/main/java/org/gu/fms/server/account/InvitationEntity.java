package org.gu.fms.server.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Invitation of a member by the owner (V10). Only the hash of the secret token is stored. */
@Entity
@Table(name = "invitation")
public class InvitationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Column(nullable = false, updatable = false, length = 254)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "invited_by", nullable = false, updatable = false)
    private Long invitedBy;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "last_sent_at", nullable = false)
    private Instant lastSentAt;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "accepted_user")
    private Long acceptedUser;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected InvitationEntity() {
    }

    public InvitationEntity(long organisationId, String email, Role role, String tokenHash, long invitedBy,
                            Instant expiresAt, Instant now) {
        this.organisationId = organisationId;
        this.email = email;
        this.role = role;
        this.tokenHash = tokenHash;
        this.invitedBy = invitedBy;
        this.expiresAt = expiresAt;
        this.lastSentAt = now;
        this.createdAt = now;
    }

    public boolean isOpen(Instant now) {
        return acceptedAt == null && cancelledAt == null && expiresAt.isAfter(now);
    }

    public boolean isPending() {
        return acceptedAt == null && cancelledAt == null;
    }

    void resend(String newTokenHash, Instant newExpiry, Instant now) {
        tokenHash = newTokenHash;
        expiresAt = newExpiry;
        lastSentAt = now;
    }

    void accept(long userId, Instant now) {
        acceptedAt = now;
        acceptedUser = userId;
    }

    void cancel(Instant now) {
        cancelledAt = now;
    }

    public Long getId() { return id; }
    public Long getOrganisationId() { return organisationId; }
    public String getEmail() { return email; }
    public Role getRole() { return role; }
    public Long getInvitedBy() { return invitedBy; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getLastSentAt() { return lastSentAt; }
    public Instant getAcceptedAt() { return acceptedAt; }
    public Instant getCancelledAt() { return cancelledAt; }
    public Instant getCreatedAt() { return createdAt; }
}
