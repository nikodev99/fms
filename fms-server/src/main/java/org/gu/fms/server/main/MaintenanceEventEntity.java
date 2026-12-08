package org.gu.fms.server.main;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.maintenance.MaintenanceEvent;
import org.gu.fms.domain.maintenance.MaintenanceEvent.*;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.crud.TenantEntity;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Persistence of a {@link MaintenanceEvent}. The vehicle is written once; a cancelled intervention is frozen (the
 * database refuses any later change). {@code createdAt} is when it was recorded (the future "unpaid after 24 h" rule).
 */
@Entity
@Table(name = "maintenance_event")
public class MaintenanceEventEntity implements TenantEntity<MaintenanceEvent> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(name = "vehicle_id", nullable = false, updatable = false)
    private Long vehicleId;

    @Column(name = "type_id", nullable = false)
    private Long typeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MaintenanceKind kind;

    @Column(name = "event_date", nullable = false)
    private LocalDate date;

    private Long mileage;

    @Column(length = 200)
    private String description;

    @Column(length = 100)
    private String supplier;

    @Column(nullable = false)
    private long cost;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MaintenanceEventStatus status;

    @Column(name = "cancel_reason", length = 300)
    private String cancelReason;

    @Column(length = 1000)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MaintenanceEventEntity() {
    }

    public MaintenanceEventEntity(long organisationId, long vehicleId, Instant now) {
        this.organisationId = organisationId;
        this.vehicleId = vehicleId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    @Override
    public MaintenanceEvent toDomain(CurrencyUnit currency) {
        return new MaintenanceEvent(id, version, vehicleId, typeId, kind, date, mileage, description, supplier,
                Inputs.money(cost, currency), status, cancelReason, notes);
    }

    /** The vehicle is never copied: it is fixed at creation. */
    @Override
    public void apply(MaintenanceEvent e, Instant now) {
        typeId = e.typeId();
        kind = e.kind();
        date = e.date();
        mileage = e.mileage();
        description = e.description();
        supplier = e.supplier();
        cost = e.cost().minor();
        status = e.status();
        cancelReason = e.cancelReason();
        notes = e.notes();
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
    public MaintenanceKind getKind() { return kind; }
    public MaintenanceEventStatus getStatus() { return status; }
    public LocalDate getDate() { return date; }
    public long getCost() { return cost; }
    public Instant getCreatedAt() { return createdAt; }
}
