package org.gu.fms.server.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A sign-up waiting for the click on its e-mail link ({@code signup_request}), one per address. Holds the password
 * hash, never the password; the link token is stored as an HMAC. Rows are created by
 * {@link SignupRequestRepository#upsert} and deleted once the account exists or by the cleanup job.
 */
@Entity
@Table(name = "signup_request")
public class SignupRequestEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 254, updatable = false)
    private String email;

    @Column(name = "organisation_name", nullable = false, length = 120)
    private String organisationName;

    @Column(name = "full_name", nullable = false, length = 60)
    private String fullName;

    @Column(nullable = false, length = 20)
    private String phone;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "last_sent_at", nullable = false)
    private Instant lastSentAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected SignupRequestEntity() {
    }

    public boolean isExpired(Instant now) {
        return !expiresAt.isAfter(now);
    }

    /** True if the last e-mail went out after {@code cutoff}: no new one yet (anti-spam). */
    boolean sentAfter(Instant cutoff) {
        return lastSentAt.isAfter(cutoff);
    }

    /** New link: the previous one stops working. */
    void renewToken(String newTokenHash, Instant newExpiresAt, Instant now) {
        tokenHash = newTokenHash;
        expiresAt = newExpiresAt;
        lastSentAt = now;
    }

    String getPasswordHash() { return passwordHash; }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getOrganisationName() { return organisationName; }
    public String getFullName() { return fullName; }
    public String getPhone() { return phone; }
    public Instant getExpiresAt() { return expiresAt; }

    @Override
    public String toString() {
        return "SignupRequestEntity[id=" + id + ", email=" + email + "]";
    }
}
