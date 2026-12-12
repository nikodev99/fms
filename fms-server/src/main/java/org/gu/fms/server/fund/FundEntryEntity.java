package org.gu.fms.server.fund;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.gu.fms.domain.fund.FundEntryKind;

import java.time.Instant;
import java.time.LocalDate;

/** A movement of a fund, signed (+ into the fund). Never changed: a spending is given back by a REVERSAL. */
@Entity
@Table(name = "fund_entry")
public class FundEntryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Column(name = "fund_id", nullable = false, updatable = false)
    private Long fundId;

    @Column(name = "entry_date", nullable = false, updatable = false)
    private LocalDate date;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12, updatable = false)
    private FundEntryKind kind;

    @Column(nullable = false, updatable = false)
    private long amount;

    @Column(name = "allocation_id", updatable = false)
    private Long allocationId;

    @Column(name = "transaction_id", updatable = false)
    private Long transactionId;

    @Column(name = "reversal_of_id", updatable = false)
    private Long reversalOfId;

    @Column(name = "peer_fund_id", updatable = false)
    private Long peerFundId;

    @Column(length = 40, updatable = false)
    private String basis;

    @Column(nullable = false, length = 200, updatable = false)
    private String label;

    @Column(name = "created_by", nullable = false, length = 100, updatable = false)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected FundEntryEntity() {
    }

    public FundEntryEntity(long organisationId, long fundId, LocalDate date, FundEntryKind kind, long amount,
                           Long allocationId, Long transactionId, Long reversalOfId, Long peerFundId, String basis,
                           String label, String createdBy, Instant now) {
        this.organisationId = organisationId;
        this.fundId = fundId;
        this.date = date;
        this.kind = kind;
        this.amount = amount;
        this.allocationId = allocationId;
        this.transactionId = transactionId;
        this.reversalOfId = reversalOfId;
        this.peerFundId = peerFundId;
        this.basis = basis;
        this.label = label.length() > 200 ? label.substring(0, 200) : label;
        this.createdBy = createdBy;
        this.createdAt = now;
    }

    public Long getId() { return id; }

    public Long getFundId() { return fundId; }

    public LocalDate getDate() { return date; }

    public FundEntryKind getKind() { return kind; }

    public long getAmount() { return amount; }

    public Long getTransactionId() { return transactionId; }

    public Long getPeerFundId() { return peerFundId; }

    public String getBasis() { return basis; }

    public String getLabel() { return label; }

    public String getCreatedBy() { return createdBy; }

    public Instant getCreatedAt() { return createdAt; }
}
