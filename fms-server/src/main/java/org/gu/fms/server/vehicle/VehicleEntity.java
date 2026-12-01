package org.gu.fms.server.vehicle;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.domain.vehicle.AcquisitionMethod;
import org.gu.fms.domain.vehicle.Vehicle;
import org.gu.fms.domain.vehicle.VehicleStatus;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Persistence of the domain {@link Vehicle}. No business rule here: the service converts to the domain record,
 * applies {@code VehicleRules} (same code as the desktop), then copies the result back with {@link #apply}.
 * Amounts are minor units of the organisation currency.
 */
@Entity
@Table(name = "vehicle")
public class VehicleEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(nullable = false, length = 20)
    private String registration;

    @Column(nullable = false, length = 40)
    private String make;

    @Column(nullable = false, length = 40)
    private String model;

    @Column(name = "category_id", nullable = false)
    private Long categoryId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private VehicleStatus status;

    @Column(name = "acquisition_date")
    private LocalDate acquisitionDate;

    @Column(name = "service_date", nullable = false)
    private LocalDate serviceDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "acquisition_method", length = 10)
    private AcquisitionMethod acquisitionMethod;

    @Column(name = "purchase_price")
    private Long purchasePrice;

    @Column(name = "current_mileage")
    private Long currentMileage;

    @Column(name = "repair_threshold")
    private Long repairThreshold;

    @Column(length = 1000)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected VehicleEntity() {
    }

    public VehicleEntity(Long organisationId, Instant now) {
        this.organisationId = organisationId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public Vehicle toDomain(CurrencyUnit currency) {
        return new Vehicle(id, version, registration, make, model, categoryId, status, acquisitionDate, serviceDate,
                acquisitionMethod, money(purchasePrice, currency), currentMileage, money(repairThreshold, currency),
                notes);
    }

    /** Copies a validated, normalised domain vehicle (identity, version and organisation are never copied). */
    public void apply(Vehicle v, Instant now) {
        registration = v.registration();
        make = v.make();
        model = v.model();
        categoryId = v.categoryId();
        status = v.status();
        acquisitionDate = v.acquisitionDate();
        serviceDate = v.serviceDate();
        acquisitionMethod = v.acquisitionMethod();
        purchasePrice = minor(v.purchasePrice());
        currentMileage = v.currentMileage();
        repairThreshold = minor(v.repairThreshold());
        notes = v.notes();
        updatedAt = now;
    }

    private static Money money(Long minor, CurrencyUnit currency) {
        return minor == null ? null : Money.of(minor, currency);
    }

    private static Long minor(Money money) {
        return money == null ? null : money.minor();
    }

    public Long getId() { return id; }
    public Long getOrganisationId() { return organisationId; }
    public long getVersion() { return version; }
    public String getRegistration() { return registration; }
    public String getMake() { return make; }
    public String getModel() { return model; }
    public Long getCategoryId() { return categoryId; }
    public VehicleStatus getStatus() { return status; }
    public LocalDate getAcquisitionDate() { return acquisitionDate; }
    public LocalDate getServiceDate() { return serviceDate; }
    public AcquisitionMethod getAcquisitionMethod() { return acquisitionMethod; }
    public Long getPurchasePrice() { return purchasePrice; }
    public Long getCurrentMileage() { return currentMileage; }
    public Long getRepairThreshold() { return repairThreshold; }
    public String getNotes() { return notes; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
