package org.gu.fms.server.driver;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.driver.DriverAssignment;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.crud.TenantEntity;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Persistence of a {@link DriverAssignment}. Driver, vehicle and role are written once (the database refuses a change,
 * the service says why first); the dates, the expected amount and the notes can change.
 */
@Entity
@Table(name = "driver_assignment")
public class DriverAssignmentEntity implements TenantEntity<DriverAssignment> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(name = "driver_id", nullable = false, updatable = false)
    private Long driverId;

    @Column(name = "vehicle_id", nullable = false, updatable = false)
    private Long vehicleId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15, updatable = false)
    private DriverAssignment.AssignmentRole role;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "expected_daily")
    private Long expectedDaily;

    @Column(length = 500)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DriverAssignmentEntity() {
    }

    public DriverAssignmentEntity(long organisationId, DriverAssignment a, Instant now) {
        this.organisationId = organisationId;
        this.driverId = a.driverId();
        this.vehicleId = a.vehicleId();
        this.role = a.role();
        this.createdAt = now;
        apply(a, now);
    }

    @Override
    public DriverAssignment toDomain(CurrencyUnit currency) {
        return new DriverAssignment(id, version, driverId, vehicleId, role, startDate, endDate,
                Inputs.money(expectedDaily, currency), notes);
    }

    /** Parties (driver, vehicle, role) are never copied: they are fixed at creation. */
    @Override
    public void apply(DriverAssignment a, Instant now) {
        startDate = a.startDate();
        endDate = a.endDate();
        expectedDaily = Inputs.minor(a.expectedDaily());
        notes = a.notes();
        updatedAt = now;
    }

    @Override
    public Long getId() { return id; }
    @Override
    public Long getOrganisationId() { return organisationId; }
    @Override
    public long getVersion() { return version; }
    public Long getDriverId() { return driverId; }
    public Long getVehicleId() { return vehicleId; }
    public DriverAssignment.AssignmentRole getRole() { return role; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public Long getExpectedDaily() { return expectedDaily; }
    public String getNotes() { return notes; }

    public boolean isActiveOn(LocalDate day) {
        return !day.isBefore(startDate) && (endDate == null || !day.isAfter(endDate));
    }
}
