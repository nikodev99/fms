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
import org.gu.fms.domain.finance.FinancialTransaction;
import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.domain.finance.TransactionNature;
import org.gu.fms.domain.finance.TransactionSource;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A movement of the single cash ledger. Written only by {@link Ledger}. What never changes is not updatable here and
 * is refused by the database anyway; the only updates are the reversal link (once) and today's collection
 * (amount, account, vehicle, driver, label) through {@link Ledger#amendCollection}.
 */
@Entity
@Table(name = "financial_transaction")
public class FinancialTransactionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(name = "tx_date", nullable = false, updatable = false)
    private LocalDate date;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private TransactionDirection direction;

    @Column(name = "category_id", nullable = false, updatable = false)
    private Long categoryId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private TransactionNature nature;

    @Column(name = "account_id", nullable = false)
    private Long accountId;

    @Column(nullable = false)
    private long amount;

    @Column(name = "vehicle_id")
    private Long vehicleId;

    @Column(name = "driver_id")
    private Long driverId;

    @Column(length = 200)
    private String label;

    @Column(length = 60)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private TransactionSource source;

    @Column(name = "source_id", updatable = false)
    private Long sourceId;

    @Column(name = "reversal_of_id", updatable = false)
    private Long reversalOfId;

    @Column(name = "reversed_by_id")
    private Long reversedById;

    @Column(name = "user_name", nullable = false, length = 100, updatable = false)
    private String userName;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FinancialTransactionEntity() {
    }

    /** New entry from a checked domain record (nature already copied from the category). */
    public FinancialTransactionEntity(long organisationId, FinancialTransaction t, Instant now) {
        this.organisationId = organisationId;
        this.date = t.date();
        this.recordedAt = t.recordedAt();
        this.direction = t.direction();
        this.categoryId = t.categoryId();
        this.nature = t.nature();
        this.accountId = t.accountId();
        this.amount = t.amount().minor();
        this.vehicleId = t.vehicleId();
        this.driverId = t.driverId();
        this.label = t.label();
        this.reference = t.reference();
        this.source = t.source();
        this.sourceId = t.sourceId();
        this.reversalOfId = t.reversalOfId();
        this.userName = t.userName();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public FinancialTransaction toDomain(CurrencyUnit currency) {
        return new FinancialTransaction(id, version, date, recordedAt, direction, categoryId, nature, accountId,
                Money.of(amount, currency), vehicleId, driverId, label, reference, source, sourceId, reversalOfId,
                reversedById, userName);
    }

    public void markReversed(long reversalId, Instant now) {
        reversedById = reversalId;
        updatedAt = now;
    }

    /** Today's collection changed (amount, account, vehicle, driver, label). */
    public void amendCollection(FinancialTransaction after, Instant now) {
        accountId = after.accountId();
        amount = after.amount().minor();
        vehicleId = after.vehicleId();
        driverId = after.driverId();
        label = after.label();
        updatedAt = now;
    }

    /** Effect on the account balance, in minor units. */
    public long signed() {
        return direction.sign() * amount;
    }

    public Long getId() { return id; }
    public Long getOrganisationId() { return organisationId; }
    public long getVersion() { return version; }
    public LocalDate getDate() { return date; }
    public Instant getRecordedAt() { return recordedAt; }
    public TransactionDirection getDirection() { return direction; }
    public Long getCategoryId() { return categoryId; }
    public TransactionNature getNature() { return nature; }
    public Long getAccountId() { return accountId; }
    public long getAmount() { return amount; }
    public Long getVehicleId() { return vehicleId; }
    public Long getDriverId() { return driverId; }
    public String getLabel() { return label; }
    public String getReference() { return reference; }
    public TransactionSource getSource() { return source; }
    public Long getSourceId() { return sourceId; }
    public Long getReversalOfId() { return reversalOfId; }
    public Long getReversedById() { return reversedById; }
    public String getUserName() { return userName; }
}
