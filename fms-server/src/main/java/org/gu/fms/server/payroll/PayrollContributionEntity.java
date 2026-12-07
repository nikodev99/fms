package org.gu.fms.server.payroll;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.payroll.ContributionGroup;
import org.gu.fms.domain.payroll.ContributionPayer;
import org.gu.fms.domain.payroll.PayrollContribution;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.crud.TenantEntity;

import java.time.Instant;
import java.time.LocalDate;

/** Persistence of {@link PayrollContribution}: rate in basis points, ceiling and floor in minor units. */
@Entity
@Table(name = "payroll_contribution")
public class PayrollContributionEntity implements TenantEntity<PayrollContribution> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(nullable = false, length = 40)
    private String code;

    @Column(nullable = false, length = 80)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "contribution_group", nullable = false, length = 20)
    private ContributionGroup group;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ContributionPayer payer;

    @Column(name = "rate_bp", nullable = false)
    private int rateBp;

    @Column(name = "monthly_ceiling")
    private Long monthlyCeiling;

    @Column(name = "monthly_floor")
    private Long monthlyFloor;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "legal_source", nullable = false, length = 300)
    private String legalSource;

    @Column(nullable = false)
    private boolean verified;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PayrollContributionEntity() {
    }

    public PayrollContributionEntity(Long organisationId, Instant now) {
        this.organisationId = organisationId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    @Override
    public PayrollContribution toDomain(CurrencyUnit currency) {
        return new PayrollContribution(id, version, code, name, group, payer, Inputs.ofBasisPoints(rateBp),
                Inputs.money(monthlyCeiling, currency), Inputs.money(monthlyFloor, currency), enabled, effectiveFrom,
                legalSource, verified);
    }

    @Override
    public void apply(PayrollContribution c, Instant now) {
        code = c.code();
        name = c.name();
        group = c.group();
        payer = c.payer();
        rateBp = Inputs.basisPoints(c.rate());
        monthlyCeiling = Inputs.minor(c.monthlyCeiling());
        monthlyFloor = Inputs.minor(c.monthlyFloor());
        enabled = c.enabled();
        effectiveFrom = c.effectiveFrom();
        legalSource = c.legalSource();
        verified = c.verified();
        updatedAt = now;
    }

    @Override
    public Long getId() { return id; }
    @Override
    public Long getOrganisationId() { return organisationId; }
    @Override
    public long getVersion() { return version; }
}
