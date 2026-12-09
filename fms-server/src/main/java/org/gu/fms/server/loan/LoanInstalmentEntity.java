package org.gu.fms.server.loan;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.loan.InstalmentStatus;
import org.gu.fms.domain.loan.LoanInstalment;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;

import java.time.Instant;
import java.time.LocalDate;

/** An instalment of a loan: amounts fixed by the schedule; status and payment links move. */
@Entity
@Table(name = "loan_instalment")
public class LoanInstalmentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(name = "loan_id", nullable = false, updatable = false)
    private Long loanId;

    @Column(nullable = false, updatable = false)
    private int seq;

    @Column(name = "due_date", nullable = false, updatable = false)
    private LocalDate dueDate;

    @Column(nullable = false, updatable = false)
    private long principal;

    @Column(nullable = false, updatable = false)
    private long interest;

    @Column(nullable = false, updatable = false)
    private long insurance;

    @Column(nullable = false, updatable = false)
    private long total;

    @Column(name = "balance_after", nullable = false, updatable = false)
    private long balanceAfter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private InstalmentStatus status;

    @Column(name = "paid_on")
    private LocalDate paidOn;

    @Column(name = "account_id")
    private Long accountId;

    @Column(name = "principal_tx_id")
    private Long principalTxId;

    @Column(name = "interest_tx_id")
    private Long interestTxId;

    @Column(name = "insurance_tx_id")
    private Long insuranceTxId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected LoanInstalmentEntity() {
    }

    public LoanInstalmentEntity(long organisationId, LoanInstalment i, Instant now) {
        this.organisationId = organisationId;
        this.loanId = i.loanId();
        this.seq = i.seq();
        this.dueDate = i.dueDate();
        this.principal = i.principal().minor();
        this.interest = i.interest().minor();
        this.insurance = i.insurance().minor();
        this.total = i.total().minor();
        this.balanceAfter = i.balanceAfter().minor();
        this.createdAt = now;
        apply(i, now);
    }

    /** Copies the status and the payment of {@code i}. */
    public void apply(LoanInstalment i, Instant now) {
        status = i.status();
        paidOn = i.paidOn();
        accountId = i.accountId();
        principalTxId = i.principalTxId();
        interestTxId = i.interestTxId();
        insuranceTxId = i.insuranceTxId();
        updatedAt = now;
    }

    public LoanInstalment toDomain(CurrencyUnit currency) {
        return new LoanInstalment(id, version, loanId, seq, dueDate, Money.of(principal, currency),
                Money.of(interest, currency), Money.of(insurance, currency), Money.of(total, currency),
                Money.of(balanceAfter, currency), status, paidOn, accountId, principalTxId, interestTxId,
                insuranceTxId);
    }

    public Long getId() { return id; }
    public Long getLoanId() { return loanId; }
    public int getSeq() { return seq; }
    public LocalDate getDueDate() { return dueDate; }
    public long getPrincipal() { return principal; }
    public long getTotal() { return total; }
    public InstalmentStatus getStatus() { return status; }
}
