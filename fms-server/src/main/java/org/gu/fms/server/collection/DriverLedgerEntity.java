package org.gu.fms.server.collection;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.gu.fms.domain.collection.DriverLedgerEntry;
import org.gu.fms.domain.collection.LedgerRubric;
import org.gu.fms.domain.collection.LedgerSource;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;

import java.time.Instant;
import java.time.LocalDate;

/** Movement of a driver account: insert only (an error is corrected by the opposite movement). */
@Entity
@Table(name = "driver_ledger")
public class DriverLedgerEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Column(name = "entry_date", nullable = false, updatable = false)
    private LocalDate date;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    @Column(name = "driver_id", nullable = false, updatable = false)
    private Long driverId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15, updatable = false)
    private LedgerRubric rubric;

    @Column(nullable = false, updatable = false)
    private long amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private LedgerSource source;

    @Column(name = "source_id", updatable = false)
    private Long sourceId;

    @Column(nullable = false, length = 200, updatable = false)
    private String label;

    @Column(name = "user_name", nullable = false, length = 100, updatable = false)
    private String userName;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected DriverLedgerEntity() {
    }

    public DriverLedgerEntity(long organisationId, DriverLedgerEntry e) {
        this.organisationId = organisationId;
        this.date = e.date();
        this.recordedAt = e.recordedAt();
        this.driverId = e.driverId();
        this.rubric = e.rubric();
        this.amount = e.amount().minor();
        this.source = e.source();
        this.sourceId = e.sourceId();
        this.label = e.label();
        this.userName = e.userName();
        this.createdAt = e.recordedAt();
    }

    public DriverLedgerEntry toDomain(CurrencyUnit currency) {
        return new DriverLedgerEntry(id, 0, date, recordedAt, driverId, rubric, Money.of(amount, currency), source,
                sourceId, label, userName);
    }

    public Long getId() { return id; }
    public LocalDate getDate() { return date; }
    public Instant getRecordedAt() { return recordedAt; }
    public Long getDriverId() { return driverId; }
    public LedgerRubric getRubric() { return rubric; }
    public long getAmount() { return amount; }
    public LedgerSource getSource() { return source; }
    public Long getSourceId() { return sourceId; }
    public String getLabel() { return label; }
    public String getUserName() { return userName; }
}
