package org.gu.fms.server.fund;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

/** A line of the gaps register (information only, decision of 12/12/2026). A cancelled payslip adds the opposite. */
@Entity
@Table(name = "fund_regularisation")
public class FundRegularisationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Column(name = "payslip_id", nullable = false, updatable = false)
    private Long payslipId;

    @Column(name = "fund_id", nullable = false, updatable = false)
    private Long fundId;

    @Column(nullable = false, updatable = false)
    private LocalDate period;

    @Column(nullable = false, updatable = false)
    private long estimated;

    @Column(nullable = false, updatable = false)
    private long actual;

    @Column(nullable = false, updatable = false)
    private long gap;

    @Column(nullable = false, updatable = false)
    private long withheld;

    @Column(name = "reversal_of_id", updatable = false)
    private Long reversalOfId;

    @Column(name = "created_by", nullable = false, length = 100, updatable = false)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected FundRegularisationEntity() {
    }

    public FundRegularisationEntity(long organisationId, long payslipId, long fundId, LocalDate period, long estimated,
                                    long actual, long withheld, Long reversalOfId, String createdBy, Instant now) {
        this.organisationId = organisationId;
        this.payslipId = payslipId;
        this.fundId = fundId;
        this.period = period;
        this.estimated = estimated;
        this.actual = actual;
        this.gap = actual - estimated;
        this.withheld = withheld;
        this.reversalOfId = reversalOfId;
        this.createdBy = createdBy;
        this.createdAt = now;
    }

    public Long getId() { return id; }

    public Long getPayslipId() { return payslipId; }

    public Long getFundId() { return fundId; }

    public LocalDate getPeriod() { return period; }

    public long getEstimated() { return estimated; }

    public long getActual() { return actual; }

    public long getGap() { return gap; }

    public long getWithheld() { return withheld; }

    public Long getReversalOfId() { return reversalOfId; }

    public Instant getCreatedAt() { return createdAt; }
}
