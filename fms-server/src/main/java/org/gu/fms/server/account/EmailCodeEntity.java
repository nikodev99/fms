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
 * A 6-digit code sent by e-mail ({@code email_code}), stored as an HMAC. The id is the challenge id given to the
 * browser: random, so it cannot be guessed from another one. Rules in {@link EmailCodes}.
 */
@Entity
@Table(name = "email_code")
public class EmailCodeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private EmailCodes.Purpose purpose;

    @Column(name = "code_hash", nullable = false, length = 64)
    private String codeHash;

    @Column(nullable = false)
    private int attempts;

    @Column(nullable = false)
    private int sends;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "last_sent_at", nullable = false)
    private Instant lastSentAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected EmailCodeEntity() {
    }

    EmailCodeEntity(long userId, EmailCodes.Purpose purpose, String codeHash, Instant expiresAt, Instant now) {
        this.userId = userId;
        this.purpose = purpose;
        this.codeHash = codeHash;
        this.sends = 1;
        this.expiresAt = expiresAt;
        this.lastSentAt = now;
        this.createdAt = now;
    }

    /** Not used, not expired, and fewer than {@code maxAttempts} wrong entries. */
    boolean isUsable(Instant now, int maxAttempts) {
        return consumedAt == null && expiresAt.isAfter(now) && attempts < maxAttempts;
    }

    void consume(Instant now) {
        consumedAt = now;
    }

    /** Counts a wrong entry; the last allowed one closes the code. @return attempts left */
    int recordWrongAttempt(Instant now, int maxAttempts) {
        attempts++;
        int left = Math.max(0, maxAttempts - attempts);
        if (left == 0) {
            consumedAt = now;
        }
        return left;
    }

    /** Same challenge, new code: the wrong entries of the previous code no longer count. */
    void resend(String newCodeHash, Instant newExpiresAt, Instant now) {
        codeHash = newCodeHash;
        attempts = 0;
        sends++;
        expiresAt = newExpiresAt;
        lastSentAt = now;
    }

    String getCodeHash() { return codeHash; }

    public UUID getId() { return id; }
    public long getUserId() { return userId; }
    public EmailCodes.Purpose getPurpose() { return purpose; }
    public int getAttempts() { return attempts; }
    public int getSends() { return sends; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getLastSentAt() { return lastSentAt; }
    public Instant getConsumedAt() { return consumedAt; }
}
