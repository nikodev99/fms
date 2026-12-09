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
import java.util.UUID;

/**
 * One issued refresh token ({@code refresh_token}), stored as an HMAC. A family is one login on one device; each
 * refresh revokes the presented token (ROTATED) and issues the next one in the same family. See {@link Sessions}.
 */
@Entity
@Table(name = "refresh_token")
public class RefreshTokenEntity {

    public enum RevokeReason {
        ROTATED, LOGOUT, REUSE_DETECTED, PASSWORD_RESET, TWO_FACTOR_CHANGED, USER_DISABLED, IDLE_TIMEOUT,
        /** Closed from the profile, from another device. */
        SIGNED_OUT_REMOTELY,
        /** The password was changed from the profile (the current device stays signed in). */
        PASSWORD_CHANGED,
        /** The owner changed the member's role: the next sign-in carries the new one. */
        ROLE_CHANGED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "family_id", nullable = false, updatable = false)
    private UUID familyId;

    @Column(name = "token_hash", nullable = false, length = 64, updatable = false)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "family_expires_at", nullable = false, updatable = false)
    private Instant familyExpiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "revoke_reason", length = 30)
    private RevokeReason revokeReason;

    @Column(name = "user_agent", length = 255, updatable = false)
    private String userAgent;

    @Column(name = "ip_address", length = 45, updatable = false)
    private String ipAddress;

    /** Last user activity reported by the browser while this token was current (V6). */
    @Column(name = "last_activity_at")
    private Instant lastActivityAt;

    protected RefreshTokenEntity() {
    }

    RefreshTokenEntity(long userId, UUID familyId, String tokenHash, Instant expiresAt, Instant familyExpiresAt,
                       String userAgent, String ipAddress, Instant now) {
        this.userId = userId;
        this.familyId = familyId;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.familyExpiresAt = familyExpiresAt;
        this.userAgent = userAgent;
        this.ipAddress = ipAddress;
        this.createdAt = now;
    }

    void revoke(RevokeReason reason, Instant now) {
        revokedAt = now;
        revokeReason = reason;
    }

    /** The browser reports that the user is working (POST /api/auth/activity). */
    void recordActivity(Instant now) {
        lastActivityAt = now;
    }

    /** Latest proof of activity on this session: the reported activity, or the issue of this token (a refresh). */
    public Instant lastActivity() {
        return lastActivityAt != null && lastActivityAt.isAfter(createdAt) ? lastActivityAt : createdAt;
    }

    public Long getId() { return id; }
    public String getUserAgent() { return userAgent; }
    public String getIpAddress() { return ipAddress; }
    public Instant getCreatedAt() { return createdAt; }
    public long getUserId() { return userId; }
    public UUID getFamilyId() { return familyId; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getFamilyExpiresAt() { return familyExpiresAt; }
    public Instant getRevokedAt() { return revokedAt; }
    public RevokeReason getRevokeReason() { return revokeReason; }
}
