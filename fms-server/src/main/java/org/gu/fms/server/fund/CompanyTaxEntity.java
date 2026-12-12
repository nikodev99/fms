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
import org.gu.fms.domain.fund.CompanyTax;
import org.gu.fms.domain.fund.TaxPeriodicity;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.server.platform.crud.TenantEntity;

import java.time.Instant;

/** Persistence of a {@link CompanyTax}. */
@Entity
@Table(name = "company_tax")
public class CompanyTaxEntity implements TenantEntity<CompanyTax> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false)
    private long amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TaxPeriodicity periodicity;

    @Column(nullable = false)
    private boolean active = true;

    @Column(length = 500)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CompanyTaxEntity() {
    }

    public CompanyTaxEntity(Long organisationId, Instant now) {
        this.organisationId = organisationId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    @Override
    public CompanyTax toDomain(CurrencyUnit currency) {
        return new CompanyTax(id, version, name, Money.of(amount, currency), periodicity, active, notes);
    }

    @Override
    public void apply(CompanyTax t, Instant now) {
        name = t.name();
        amount = t.amount().minor();
        periodicity = t.periodicity();
        active = t.active();
        notes = t.notes();
        updatedAt = now;
    }

    @Override
    public Long getId() { return id; }

    @Override
    public Long getOrganisationId() { return organisationId; }

    @Override
    public long getVersion() { return version; }
}
