package org.gu.fms.server.platform.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.Immutable;

import java.time.Instant;

/**
 * One line of the audit journal ({@code audit_log}). Insert-only: {@link Immutable} for Hibernate, and a trigger
 * refuses UPDATE and DELETE in the database. Before/after states are JSON, written as jsonb.
 */
@Entity
@Immutable
@Table(name = "audit_log")
public class AuditLogEntity {

    public enum Action { CREATE, UPDATE, DELETE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false)
    private Long organisationId;

    @Column(name = "entity_type", nullable = false, length = 40)
    private String entityType;

    @Column(name = "entity_id", nullable = false)
    private Long entityId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Action action;

    @Column(nullable = false, length = 100)
    private String actor;

    @Column(columnDefinition = "text")
    private String reason;

    @Column(name = "before_data", columnDefinition = "jsonb")
    @ColumnTransformer(write = "cast(? as jsonb)")
    private String beforeData;

    @Column(name = "after_data", columnDefinition = "jsonb")
    @ColumnTransformer(write = "cast(? as jsonb)")
    private String afterData;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    protected AuditLogEntity() {
    }

    AuditLogEntity(long organisationId, String entityType, long entityId, Action action, String actor, String reason,
                   String beforeJson, String afterJson, Instant occurredAt) {
        this.organisationId = organisationId;
        this.entityType = entityType;
        this.entityId = entityId;
        this.action = action;
        this.actor = actor;
        this.reason = reason;
        this.beforeData = beforeJson;
        this.afterData = afterJson;
        this.occurredAt = occurredAt;
    }

    public Long getId() { return id; }
    public long getOrganisationId() { return organisationId; }
    public String getEntityType() { return entityType; }
    public long getEntityId() { return entityId; }
    public Action getAction() { return action; }
    public String getActor() { return actor; }
    public String getReason() { return reason; }
    public String getBeforeData() { return beforeData; }
    public String getAfterData() { return afterData; }
    public Instant getOccurredAt() { return occurredAt; }
}
