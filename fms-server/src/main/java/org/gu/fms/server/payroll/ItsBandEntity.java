package org.gu.fms.server.payroll;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.payroll.ItsBand;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.crud.TenantEntity;

import java.time.Instant;
import java.time.LocalDate;

/** Persistence of an {@link ItsBand} (annual scale per part): limit and flat amount in minor units, rate in bp. */
@Entity
@Table(name = "its_band")
public class ItsBandEntity implements TenantEntity<ItsBand> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "up_to")
    private Long upTo;

    @Column(name = "rate_bp")
    private Integer rateBp;

    @Column(name = "fixed_amount")
    private Long fixedAmount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ItsBandEntity() {
    }

    public ItsBandEntity(Long organisationId, Instant now) {
        this.organisationId = organisationId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    @Override
    public ItsBand toDomain(CurrencyUnit currency) {
        return new ItsBand(id, version, effectiveFrom, Inputs.money(upTo, currency), Inputs.ofBasisPoints(rateBp),
                Inputs.money(fixedAmount, currency));
    }

    @Override
    public void apply(ItsBand b, Instant now) {
        effectiveFrom = b.effectiveFrom();
        upTo = Inputs.minor(b.upTo());
        rateBp = Inputs.basisPoints(b.rate());
        fixedAmount = Inputs.minor(b.fixedAmount());
        updatedAt = now;
    }

    @Override
    public Long getId() { return id; }
    @Override
    public Long getOrganisationId() { return organisationId; }
    @Override
    public long getVersion() { return version; }
    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public Long getUpTo() { return upTo; }
}
