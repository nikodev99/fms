package org.gu.fms.server.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

/**
 * A person who signs in ({@code app_user}). Never deleted: a user who leaves is DISABLED, so the audit journal and the
 * security trail keep pointing at the row.
 * <p>
 * Every change goes through a row loaded with {@link UserAccountRepository#lockById} (SELECT ... FOR UPDATE), loaded
 * <em>before</em> anything else reads the user in the same transaction: simultaneous wrong passwords are counted one
 * after the other, never lost. The password hash never leaves the account package.
 */
@Entity
@Table(name = "app_user")
public class UserAccountEntity {

    public enum Status { ACTIVE, DISABLED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    private long version;

    /** Normalised by {@code AccountRules.normalizeEmail} (lower case); unique. */
    @Column(nullable = false, length = 254, updatable = false)
    private String email;

    @Column(name = "full_name", nullable = false, length = 60)
    private String fullName;

    @Column(length = 20)
    private String phone;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "email_verified_at", nullable = false, updatable = false)
    private Instant emailVerifiedAt;

    @Column(name = "two_factor_enabled", nullable = false)
    private boolean twoFactorEnabled;

    @Column(name = "failed_logins", nullable = false)
    private int failedLogins;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "password_changed_at", nullable = false)
    private Instant passwordChangedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserAccountEntity() {
    }

    /** Account created by the click on a sign-up link: that click verified the address. */
    public static UserAccountEntity verified(String email, String fullName, String phone, String passwordHash,
                                             Instant now) {
        UserAccountEntity u = new UserAccountEntity();
        u.email = email;
        u.fullName = fullName;
        u.phone = phone;
        u.passwordHash = passwordHash;
        u.status = Status.ACTIVE;
        u.emailVerifiedAt = now;
        u.passwordChangedAt = now;
        u.createdAt = now;
        u.updatedAt = now;
        return u;
    }

    /** Account created by accepting an invitation: the click on the invitation link verified the address. */
    public static UserAccountEntity invited(String email, String fullName, String phone, String passwordHash,
                                            Instant now) {
        return verified(email, fullName, phone, passwordHash, now);
    }

    void rename(String newFullName, String newPhone, Instant now) {
        fullName = newFullName;
        phone = newPhone;
        updatedAt = now;
    }

    /** New address, verified by the link sent to it. */
    void changeEmail(String newEmail, Instant now) {
        email = newEmail;
        emailVerifiedAt = now;
        updatedAt = now;
    }

    void setStatus(Status newStatus, Instant now) {
        status = newStatus;
        updatedAt = now;
    }

    public boolean isActive() {
        return status == Status.ACTIVE;
    }

    public boolean isLocked(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    /** Wrong password or wrong code. @return the number of failures since the last successful login */
    int recordFailedLogin(Instant now) {
        failedLogins++;
        updatedAt = now;
        return failedLogins;
    }

    void lockUntil(Instant until) {
        lockedUntil = until;
    }

    void recordLogin(Instant now) {
        failedLogins = 0;
        lockedUntil = null;
        lastLoginAt = now;
        updatedAt = now;
    }

    /** New password: also clears the lock, since the person proved they control the e-mail address. */
    void changePassword(String newHash, Instant now) {
        passwordHash = newHash;
        passwordChangedAt = now;
        failedLogins = 0;
        lockedUntil = null;
        updatedAt = now;
    }

    /** Same password, stronger hash parameters (after a successful login). */
    void upgradePasswordHash(String newHash) {
        passwordHash = newHash;
    }

    void setTwoFactor(boolean enabled, Instant now) {
        twoFactorEnabled = enabled;
        updatedAt = now;
    }

    String getPasswordHash() { return passwordHash; }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getFullName() { return fullName; }
    public String getPhone() { return phone; }
    public Status getStatus() { return status; }
    public boolean isTwoFactorEnabled() { return twoFactorEnabled; }
    public int getFailedLogins() { return failedLogins; }
    public Instant getLockedUntil() { return lockedUntil; }
    public Instant getLastLoginAt() { return lastLoginAt; }

    @Override
    public String toString() {
        return "UserAccountEntity[id=" + id + ", email=" + email + ", status=" + status + "]";
    }
}
