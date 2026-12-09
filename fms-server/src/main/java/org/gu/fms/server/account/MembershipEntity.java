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

/**
 * The organisation a user works for, and their role there ({@code membership}). Version 1: one organisation per
 * user, one owner per organisation (unique indexes in V4).
 */
@Entity
@Table(name = "membership")
public class MembershipEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected MembershipEntity() {
    }

    public MembershipEntity(long userId, long organisationId, Role role, Instant now) {
        this.userId = userId;
        this.organisationId = organisationId;
        this.role = role;
        this.createdAt = now;
    }

    void changeRole(Role newRole) {
        role = newRole;
    }

    public Long getId() { return id; }
    public long getUserId() { return userId; }
    public long getOrganisationId() { return organisationId; }
    public Role getRole() { return role; }
}