package org.gu.fms.server.finance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.finance.TransactionCategory;
import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.domain.finance.TransactionNature;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.platform.crud.TenantEntity;

import java.time.Instant;

/**
 * Persistence of {@link TransactionCategory}. The code and the system flag are written once, at creation by the
 * seed function (system categories); {@link #apply} never copies them, and a trigger refuses any change to a system
 * row.
 */
@Entity
@Table(name = "transaction_category")
public class TransactionCategoryEntity implements TenantEntity<TransactionCategory> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(length = 30, updatable = false)
    private String code;

    @Column(nullable = false, length = 60)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TransactionDirection direction;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionNature nature;

    @Column(name = "direct_entry", nullable = false)
    private boolean directEntry = true;

    @Column(name = "requires_vehicle", nullable = false)
    private boolean requiresVehicle;

    @Column(nullable = false, updatable = false)
    private boolean system;

    @Column(nullable = false)
    private boolean active = true;

    /** Fund (GL) that pays the outflows of this category by default (Standard, ADR SaaS-009); null = the owner's. */
    @Column(name = "fund_id")
    private Long fundId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TransactionCategoryEntity() {
    }

    /** A user category: no code, not system. */
    public TransactionCategoryEntity(Long organisationId, Instant now) {
        this.organisationId = organisationId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    @Override
    public TransactionCategory toDomain(CurrencyUnit currency) {
        return new TransactionCategory(id, version, code, name, direction, nature, directEntry, requiresVehicle, system,
                active);
    }

    @Override
    public void apply(TransactionCategory c, Instant now) {
        name = c.name();
        direction = c.direction();
        nature = c.nature();
        directEntry = c.directEntry();
        requiresVehicle = c.requiresVehicle();
        active = c.active();
        updatedAt = now;
    }

    @Override
    public Long getId() { return id; }

    public Long getFundId() { return fundId; }

    public void setFundId(Long fundId) { this.fundId = fundId; }
    @Override
    public Long getOrganisationId() { return organisationId; }
    @Override
    public long getVersion() { return version; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public TransactionDirection getDirection() { return direction; }
    public TransactionNature getNature() { return nature; }
    public boolean isDirectEntry() { return directEntry; }
    public boolean isRequiresVehicle() { return requiresVehicle; }
    public boolean isSystem() { return system; }
    public boolean isActive() { return active; }
}
