package org.gu.fms.server.collection;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.collection.CollectionEntry;
import org.gu.fms.domain.collection.CollectionKind;
import org.gu.fms.domain.collection.CollectionStatus;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Persistence of a {@link CollectionEntry} (collection or credit note). The date, kind and origin never change; a
 * credited collection and a credit note are frozen (database triggers).
 */
@Entity
@Table(name = "collection_entry")
public class CollectionEntryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(name = "entry_date", nullable = false, updatable = false)
    private LocalDate date;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    @Column(name = "driver_id", nullable = false)
    private Long driverId;

    @Column(name = "vehicle_id", nullable = false)
    private Long vehicleId;

    @Column(name = "account_id", nullable = false)
    private Long accountId;

    @Column(nullable = false)
    private long amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15, updatable = false)
    private CollectionKind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private CollectionStatus status;

    @Column(name = "origin_id", updatable = false)
    private Long originId;

    @Column(name = "transaction_id")
    private Long transactionId;

    @Column(nullable = false, length = 100, updatable = false)
    private String cashier;

    @Column(length = 300)
    private String reason;

    @Column(length = 500)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CollectionEntryEntity() {
    }

    public CollectionEntryEntity(long organisationId, CollectionEntry c, Instant now) {
        this.organisationId = organisationId;
        this.date = c.date();
        this.recordedAt = c.recordedAt();
        this.driverId = c.driverId();
        this.vehicleId = c.vehicleId();
        this.accountId = c.accountId();
        this.amount = c.amount().minor();
        this.kind = c.kind();
        this.status = c.status();
        this.originId = c.originId();
        this.cashier = c.cashier();
        this.reason = c.reason();
        this.notes = c.notes();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public CollectionEntry toDomain(CurrencyUnit currency) {
        return new CollectionEntry(id, version, date, recordedAt, driverId, vehicleId, accountId,
                Money.of(amount, currency), kind, status, originId, transactionId, cashier, reason, notes);
    }

    public void linkTransaction(long txId, Instant now) {
        transactionId = txId;
        updatedAt = now;
    }

    /** Today's change: driver, vehicle, account, amount, reason, notes. */
    public void amend(CollectionEntry after, Instant now) {
        driverId = after.driverId();
        vehicleId = after.vehicleId();
        accountId = after.accountId();
        amount = after.amount().minor();
        reason = after.reason();
        notes = after.notes();
        updatedAt = now;
    }

    public void credit(Instant now) {
        status = CollectionStatus.CREDITED;
        updatedAt = now;
    }

    public Long getId() { return id; }
    public Long getOrganisationId() { return organisationId; }
    public long getVersion() { return version; }
    public LocalDate getDate() { return date; }
    public Instant getRecordedAt() { return recordedAt; }
    public Long getDriverId() { return driverId; }
    public Long getVehicleId() { return vehicleId; }
    public Long getAccountId() { return accountId; }
    public long getAmount() { return amount; }
    public CollectionKind getKind() { return kind; }
    public CollectionStatus getStatus() { return status; }
    public Long getOriginId() { return originId; }
    public Long getTransactionId() { return transactionId; }
    public String getCashier() { return cashier; }
    public String getReason() { return reason; }
    public String getNotes() { return notes; }

    /** Effect on the driver's received sums: + collection, - credit note. */
    public long signed() {
        return kind == CollectionKind.CREDIT_NOTE ? -amount : amount;
    }
}
