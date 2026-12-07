package org.gu.fms.server.vehicle;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.vehicle.VehicleCategory;
import org.gu.fms.server.platform.crud.TenantEntity;

import java.time.Instant;

/** Persistence of {@link VehicleCategory} for one organisation. Rules stay in the domain. */
@Entity
@Table(name = "vehicle_category")
public class VehicleCategoryEntity implements TenantEntity<VehicleCategory> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(nullable = false, length = 40)
    private String name;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected VehicleCategoryEntity() {
    }

    public VehicleCategoryEntity(Long organisationId, String name, int sortOrder, Instant now) {
        this.organisationId = organisationId;
        this.name = name;
        this.sortOrder = sortOrder;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** New category, filled by {@link #apply} (Settings › Fleet). */
    public VehicleCategoryEntity(Long organisationId, Instant now) {
        this(organisationId, null, 0, now);
    }

    /** Desktop ADR-004: no vehicle category is "system" anymore. */
    public VehicleCategory toDomain() {
        return new VehicleCategory(id, version, name, sortOrder, active, false);
    }

    @Override
    public VehicleCategory toDomain(CurrencyUnit currency) {
        return toDomain();
    }

    @Override
    public void apply(VehicleCategory c, Instant now) {
        name = c.name();
        sortOrder = c.sortOrder();
        active = c.active();
        updatedAt = now;
    }

    @Override
    public Long getId() { return id; }
    @Override
    public Long getOrganisationId() { return organisationId; }
    @Override
    public long getVersion() { return version; }
    public String getName() { return name; }
    public int getSortOrder() { return sortOrder; }
    public boolean isActive() { return active; }
}
