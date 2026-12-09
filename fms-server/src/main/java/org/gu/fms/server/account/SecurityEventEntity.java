package org.gu.fms.server.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.Immutable;

import java.time.Instant;

/**
 * One line of the security trail ({@code security_event}). Insert-only: {@link Immutable} for Hibernate, and a
 * trigger refuses UPDATE and DELETE in the database.
 */
@Entity
@Immutable
@Table(name = "security_event")
public class SecurityEventEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "organisation_id")
    private Long organisationId;

    @Column(nullable = false, length = 40)
    private String event;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(name = "user_agent", length = 255)
    private String userAgent;

    /** JSON text, written as jsonb. */
    @Column(columnDefinition = "jsonb")
    @ColumnTransformer(write = "cast(? as jsonb)")
    private String detail;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    protected SecurityEventEntity() {
    }

    SecurityEventEntity(Long userId, Long organisationId, String event, String ipAddress, String userAgent,
                        String detailJson, Instant occurredAt) {
        this.userId = userId;
        this.organisationId = organisationId;
        this.event = event;
        this.ipAddress = ipAddress;
        this.userAgent = userAgent;
        this.detail = detailJson;
        this.occurredAt = occurredAt;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getIpAddress() { return ipAddress; }
    public String getUserAgent() { return userAgent; }
    public Long getOrganisationId() { return organisationId; }
    public String getEvent() { return event; }
    public String getDetail() { return detail; }
    public Instant getOccurredAt() { return occurredAt; }
}
