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
import org.gu.fms.domain.finance.CashClosing;
import org.gu.fms.domain.finance.ClosingStatus;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;

import java.time.Instant;
import java.time.LocalDate;

/** Persistence of a {@link CashClosing}: figures fixed at insert; then the difference link (once) and the reopening. */
@Entity
@Table(name = "cash_closing")
public class CashClosingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    @Column(name = "period_start", nullable = false, updatable = false)
    private LocalDate periodStart;

    @Column(name = "closing_date", nullable = false, updatable = false)
    private LocalDate date;

    @Column(name = "opening_balance", nullable = false, updatable = false)
    private long openingBalance;

    @Column(nullable = false, updatable = false)
    private long inflows;

    @Column(nullable = false, updatable = false)
    private long outflows;

    @Column(name = "transfers_in", nullable = false, updatable = false)
    private long transfersIn;

    @Column(name = "transfers_out", nullable = false, updatable = false)
    private long transfersOut;

    @Column(nullable = false, updatable = false)
    private long expected;

    @Column(nullable = false, updatable = false)
    private long actual;

    @Column(nullable = false, updatable = false)
    private long difference;

    @Column(length = 300, updatable = false)
    private String explanation;

    @Column(name = "difference_transaction_id")
    private Long differenceTransactionId;

    @Column(nullable = false, length = 100, updatable = false)
    private String cashier;

    @Column(name = "closed_at", nullable = false, updatable = false)
    private Instant closedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ClosingStatus status;

    @Column(name = "reopen_reason", length = 300)
    private String reopenReason;

    @Column(name = "reopened_at")
    private Instant reopenedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CashClosingEntity() {
    }

    public CashClosingEntity(long organisationId, CashClosing c, Instant now) {
        this.organisationId = organisationId;
        this.accountId = c.accountId();
        this.periodStart = c.periodStart();
        this.date = c.date();
        this.openingBalance = c.openingBalance().minor();
        this.inflows = c.inflows().minor();
        this.outflows = c.outflows().minor();
        this.transfersIn = c.transfersIn().minor();
        this.transfersOut = c.transfersOut().minor();
        this.expected = c.expected().minor();
        this.actual = c.actual().minor();
        this.difference = c.difference().minor();
        this.explanation = c.explanation();
        this.cashier = c.cashier();
        this.closedAt = c.closedAt();
        this.status = ClosingStatus.CLOSED;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public CashClosing toDomain(CurrencyUnit currency) {
        return new CashClosing(id, version, accountId, periodStart, date, Money.of(openingBalance, currency),
                Money.of(inflows, currency), Money.of(outflows, currency), Money.of(transfersIn, currency),
                Money.of(transfersOut, currency), Money.of(expected, currency), Money.of(actual, currency),
                Money.of(difference, currency), explanation, differenceTransactionId, cashier, closedAt, status,
                reopenReason, reopenedAt);
    }

    public void linkDifference(long transactionId, Instant now) {
        differenceTransactionId = transactionId;
        updatedAt = now;
    }

    public void reopen(String reason, Instant now) {
        status = ClosingStatus.REOPENED;
        reopenReason = reason;
        reopenedAt = now;
        updatedAt = now;
    }

    public Long getId() { return id; }
    public Long getOrganisationId() { return organisationId; }
    public long getVersion() { return version; }
    public Long getAccountId() { return accountId; }
    public LocalDate getPeriodStart() { return periodStart; }
    public LocalDate getDate() { return date; }
    public ClosingStatus getStatus() { return status; }
    public Long getDifferenceTransactionId() { return differenceTransactionId; }
}
