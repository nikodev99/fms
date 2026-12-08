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
import org.gu.fms.domain.collection.DailyPoint;
import org.gu.fms.domain.collection.DaySituation;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;

import java.time.Instant;
import java.time.LocalDate;

/** Persistence of a {@link DailyPoint}: insert only (the database refuses any update or delete). */
@Entity
@Table(name = "daily_point")
public class DailyPointEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(name = "point_date", nullable = false, updatable = false)
    private LocalDate date;

    @Column(name = "driver_id", nullable = false, updatable = false)
    private Long driverId;

    @Column(name = "vehicle_id", updatable = false)
    private Long vehicleId;

    @Column(nullable = false, updatable = false)
    private long expected;

    @Column(nullable = false, updatable = false)
    private long received;

    @Column(nullable = false, updatable = false)
    private long difference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private DaySituation situation;

    @Column(length = 300, updatable = false)
    private String reason;

    @Column(name = "validated_by", nullable = false, length = 100, updatable = false)
    private String validatedBy;

    @Column(name = "validated_at", nullable = false, updatable = false)
    private Instant validatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, updatable = false)
    private Instant updatedAt;

    protected DailyPointEntity() {
    }

    public DailyPointEntity(long organisationId, DailyPoint p, Instant now) {
        this.organisationId = organisationId;
        this.date = p.date();
        this.driverId = p.driverId();
        this.vehicleId = p.vehicleId();
        this.expected = p.expected().minor();
        this.received = p.received().minor();
        this.difference = p.difference().minor();
        this.situation = p.situation();
        this.reason = p.reason();
        this.validatedBy = p.validatedBy();
        this.validatedAt = p.validatedAt();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public DailyPoint toDomain(CurrencyUnit currency) {
        return new DailyPoint(id, version, date, driverId, vehicleId, Money.of(expected, currency),
                Money.of(received, currency), Money.of(difference, currency), situation, reason, validatedBy,
                validatedAt);
    }

    public Long getId() { return id; }
    public LocalDate getDate() { return date; }
    public Long getDriverId() { return driverId; }
    public Long getVehicleId() { return vehicleId; }
    public long getExpected() { return expected; }
    public long getReceived() { return received; }
    public long getDifference() { return difference; }
    public DaySituation getSituation() { return situation; }
    public String getReason() { return reason; }
    public String getValidatedBy() { return validatedBy; }
    public Instant getValidatedAt() { return validatedAt; }
}
