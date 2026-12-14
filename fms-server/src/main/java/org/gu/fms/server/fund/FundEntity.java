package org.gu.fms.server.fund;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.fund.FundKind;

import java.time.Instant;

/** A fund (GL): an envelope earmarked on the real cash (ADR SaaS-009). Kind, link and number never change. */
@Entity
@Table(name = "fund")
public class FundEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private FundKind kind;

    /** GL number, 5 digits (ADR SaaS-011, {@link org.gu.fms.domain.fund.FundNumbers}). */
    @Column(nullable = false, length = 5, updatable = false)
    private String number;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(name = "allocation_rule_id", updatable = false)
    private Long allocationRuleId;

    @Column(name = "loan_id", updatable = false)
    private Long loanId;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FundEntity() {
    }

    public FundEntity(long organisationId, FundKind kind, String number, String name, Long allocationRuleId,
                      Long loanId, boolean active, Instant now) {
        this.organisationId = organisationId;
        this.kind = kind;
        this.number = number;
        this.name = name;
        this.allocationRuleId = allocationRuleId;
        this.loanId = loanId;
        this.active = active;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Name and state follow the rule or the loan; true if something changed. */
    boolean follow(String newName, boolean newActive, Instant now) {
        if (newName.equals(name) && newActive == active) {
            return false;
        }
        name = newName;
        active = newActive;
        updatedAt = now;
        return true;
    }

    public Long getId() { return id; }

    public Long getOrganisationId() { return organisationId; }

    public long getVersion() { return version; }

    public FundKind getKind() { return kind; }

    public String getNumber() { return number; }

    public String getName() { return name; }

    public Long getAllocationRuleId() { return allocationRuleId; }

    public Long getLoanId() { return loanId; }

    public boolean isActive() { return active; }
}
