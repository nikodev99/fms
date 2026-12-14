package org.gu.fms.server.allocation;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.allocation.AllocationBasis;
import org.gu.fms.domain.allocation.AllocationPurpose;
import org.gu.fms.domain.allocation.AllocationRule;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.crud.TenantEntity;

import java.time.Instant;

/** Persistence of an {@link AllocationRule} (provision), common to the whole fleet. */
@Entity
@Table(name = "allocation_rule")
public class AllocationRuleEntity implements TenantEntity<AllocationRule> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(nullable = false, length = 60)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AllocationPurpose purpose;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AllocationBasis basis;

    @Column(name = "rate_bp")
    private Integer rateBp;

    private Long amount;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false, length = 500)
    private String method;

    /** A provision for one vehicle only (Premium, ADR SaaS-013); null: the whole fleet. Kept out of the domain rule
     *  shared with the desktop, which has no such provision. */
    @Column(name = "vehicle_id")
    private Long vehicleId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AllocationRuleEntity() {
    }

    public AllocationRuleEntity(Long organisationId, Instant now) {
        this.organisationId = organisationId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    @Override
    public AllocationRule toDomain(CurrencyUnit currency) {
        return new AllocationRule(id, version, name, purpose, basis, Inputs.ofBasisPoints(rateBp),
                Inputs.money(amount, currency), active, method);
    }

    @Override
    public void apply(AllocationRule r, Instant now) {
        name = r.name();
        purpose = r.purpose();
        basis = r.basis();
        rateBp = Inputs.basisPoints(r.rate());
        amount = Inputs.minor(r.amount());
        active = r.active();
        method = r.method();
        updatedAt = now;
    }

    @Override
    public Long getId() { return id; }
    @Override
    public Long getOrganisationId() { return organisationId; }
    @Override
    public long getVersion() { return version; }
    public String getName() { return name; }
    public Long getVehicleId() { return vehicleId; }

    public void setVehicleId(Long vehicleId) {
        this.vehicleId = vehicleId;
    }
}
