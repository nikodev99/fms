package org.gu.fms.server.main;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.maintenance.MaintenancePlan;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.platform.crud.TenantEntity;

import java.time.Instant;
import java.time.LocalDate;

/** Persistence of a {@link MaintenancePlan}: the reference typed by the user, never the computed due date. */
@Entity
@Table(name = "maintenance_plan")
public class MaintenancePlanEntity implements TenantEntity<MaintenancePlan> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(name = "vehicle_id", nullable = false)
    private Long vehicleId;

    @Column(name = "type_id", nullable = false)
    private Long typeId;

    @Column(name = "interval_days")
    private Long intervalDays;

    @Column(name = "interval_km")
    private Long intervalKm;

    @Column(name = "last_done_date")
    private LocalDate lastDoneDate;

    @Column(name = "last_done_km")
    private Long lastDoneKm;

    @Column(nullable = false)
    private boolean active;

    @Column(length = 500)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MaintenancePlanEntity() {
    }

    public MaintenancePlanEntity(long organisationId, Instant now) {
        this.organisationId = organisationId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    @Override
    public MaintenancePlan toDomain(CurrencyUnit currency) {
        return new MaintenancePlan(id, version, vehicleId, typeId, intervalDays, intervalKm, lastDoneDate, lastDoneKm,
                active, notes);
    }

    @Override
    public void apply(MaintenancePlan p, Instant now) {
        vehicleId = p.vehicleId();
        typeId = p.typeId();
        intervalDays = p.intervalDays();
        intervalKm = p.intervalKm();
        lastDoneDate = p.lastDoneDate();
        lastDoneKm = p.lastDoneKm();
        active = p.active();
        notes = p.notes();
        updatedAt = now;
    }

    @Override
    public Long getId() { return id; }
    @Override
    public Long getOrganisationId() { return organisationId; }
    @Override
    public long getVersion() { return version; }
    public Long getVehicleId() { return vehicleId; }
    public Long getTypeId() { return typeId; }
    public boolean isActive() { return active; }
}
