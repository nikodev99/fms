package org.gu.fms.server.fund;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

/** A share-out: a validated batch of daily points (DAY) or a higher mileage recorded (KM). Never changed. */
@Entity
@Table(name = "fund_allocation")
public class FundAllocationEntity {

    public static final String DAY = "DAY";
    public static final String KM = "KM";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Column(name = "allocation_date", nullable = false, updatable = false)
    private LocalDate date;

    @Column(nullable = false, length = 4, updatable = false)
    private String kind;

    @Column(name = "first_of_day", nullable = false, updatable = false)
    private boolean firstOfDay;

    @Column(nullable = false, updatable = false)
    private long collections;

    @Column(name = "vehicle_id", updatable = false)
    private Long vehicleId;

    @Column(updatable = false)
    private Long km;

    @Column(name = "created_by", nullable = false, length = 100, updatable = false)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected FundAllocationEntity() {
    }

    public FundAllocationEntity(long organisationId, LocalDate date, String kind, boolean firstOfDay, long collections,
                                Long vehicleId, Long km, String createdBy, Instant now) {
        this.organisationId = organisationId;
        this.date = date;
        this.kind = kind;
        this.firstOfDay = firstOfDay;
        this.collections = collections;
        this.vehicleId = vehicleId;
        this.km = km;
        this.createdBy = createdBy;
        this.createdAt = now;
    }

    public Long getId() { return id; }

    public LocalDate getDate() { return date; }

    public String getKind() { return kind; }
}
