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
import org.gu.fms.domain.maintenance.MaintenanceType;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.platform.crud.TenantEntity;

import java.time.Instant;

/** Persistence of {@link MaintenanceType} (Settings › Fleet › Maintenance types). */
@Entity
@Table(name = "maintenance_type")
public class MaintenanceTypeEntity implements TenantEntity<MaintenanceType> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(nullable = false, length = 60)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MaintenanceEvent.MaintenanceKind kind;

    @Column(name = "default_interval_days")
    private Long defaultIntervalDays;

    @Column(name = "default_interval_km")
    private Long defaultIntervalKm;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MaintenanceTypeEntity() {
    }

    public MaintenanceTypeEntity(Long organisationId, Instant now) {
        this.organisationId = organisationId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    @Override
    public MaintenanceType toDomain(CurrencyUnit currency) {
        return new MaintenanceType(id, version, name, kind, defaultIntervalDays, defaultIntervalKm, active);
    }

    @Override
    public void apply(MaintenanceType t, Instant now) {
        name = t.name();
        kind = t.kind();
        defaultIntervalDays = t.defaultIntervalDays();
        defaultIntervalKm = t.defaultIntervalKm();
        active = t.active();
        updatedAt = now;
    }

    @Override
    public Long getId() { return id; }
    @Override
    public Long getOrganisationId() { return organisationId; }
    @Override
    public long getVersion() { return version; }
    public String getName() { return name; }
    public MaintenanceEvent.MaintenanceKind getKind() { return kind; }
    public Long getDefaultIntervalDays() { return defaultIntervalDays; }
    public Long getDefaultIntervalKm() { return defaultIntervalKm; }
    public boolean isActive() { return active; }
}
