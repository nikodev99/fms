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
import org.gu.fms.domain.finance.AccountTransfer;
import org.gu.fms.domain.finance.TransferStatus;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;

import java.time.Instant;
import java.time.LocalDate;

/** Persistence of an {@link AccountTransfer}: linked to its entries once, then only VALID → REVERSED. */
@Entity
@Table(name = "account_transfer")
public class AccountTransferEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(name = "transfer_date", nullable = false, updatable = false)
    private LocalDate date;

    @Column(name = "from_account_id", nullable = false, updatable = false)
    private Long fromAccountId;

    @Column(name = "to_account_id", nullable = false, updatable = false)
    private Long toAccountId;

    @Column(nullable = false, updatable = false)
    private long amount;

    @Column(updatable = false)
    private Long fee;

    @Column(length = 200)
    private String label;

    @Column(length = 60)
    private String reference;

    @Column(name = "out_transaction_id")
    private Long outTransactionId;

    @Column(name = "in_transaction_id")
    private Long inTransactionId;

    @Column(name = "fee_transaction_id")
    private Long feeTransactionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TransferStatus status;

    @Column(name = "reversal_reason", length = 300)
    private String reversalReason;

    @Column(name = "user_name", nullable = false, length = 100, updatable = false)
    private String userName;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AccountTransferEntity() {
    }

    public AccountTransferEntity(long organisationId, AccountTransfer t, Instant now) {
        this.organisationId = organisationId;
        this.date = t.date();
        this.fromAccountId = t.fromAccountId();
        this.toAccountId = t.toAccountId();
        this.amount = t.amount().minor();
        this.fee = t.fee() == null ? null : t.fee().minor();
        this.label = t.label();
        this.reference = t.reference();
        this.status = TransferStatus.VALID;
        this.userName = t.userName();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public AccountTransfer toDomain(CurrencyUnit currency) {
        return new AccountTransfer(id, version, date, fromAccountId, toAccountId, Money.of(amount, currency),
                fee == null ? null : Money.of(fee, currency), label, reference, outTransactionId, inTransactionId,
                feeTransactionId, status, reversalReason, userName);
    }

    public void link(long out, long in, Long feeTx, Instant now) {
        outTransactionId = out;
        inTransactionId = in;
        feeTransactionId = feeTx;
        updatedAt = now;
    }

    public void reverse(String reason, Instant now) {
        status = TransferStatus.REVERSED;
        reversalReason = reason;
        updatedAt = now;
    }

    public Long getId() { return id; }
    public Long getOrganisationId() { return organisationId; }
    public long getVersion() { return version; }
    public LocalDate getDate() { return date; }
    public Long getFromAccountId() { return fromAccountId; }
    public Long getToAccountId() { return toAccountId; }
    public long getAmount() { return amount; }
    public Long getFee() { return fee; }
    public String getLabel() { return label; }
    public String getReference() { return reference; }
    public Long getOutTransactionId() { return outTransactionId; }
    public Long getInTransactionId() { return inTransactionId; }
    public Long getFeeTransactionId() { return feeTransactionId; }
    public TransferStatus getStatus() { return status; }
    public String getReversalReason() { return reversalReason; }
    public String getUserName() { return userName; }
    public Instant getCreatedAt() { return createdAt; }
}
