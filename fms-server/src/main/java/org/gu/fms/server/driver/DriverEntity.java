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
import org.gu.fms.domain.driver.Driver;
import org.gu.fms.domain.driver.MaritalStatus;
import org.gu.fms.domain.driver.PayScheme;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.crud.TenantEntity;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Persistence of the domain {@link Driver} (the agreement only, never balances). No rule here: the service applies
 * {@code DriverRules} (same code as the desktop) and copies the result back with {@link #apply}.
 */
@Entity
@Table(name = "driver")
public class DriverEntity implements TenantEntity<Driver> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(name = "last_name", nullable = false, length = 60)
    private String lastName;

    @Column(name = "first_name", nullable = false, length = 60)
    private String firstName;

    @Column(nullable = false, length = 30)
    private String phone;

    @Column(length = 200)
    private String address;

    @Column(name = "id_number", length = 40)
    private String idNumber;

    @Column(name = "hire_date")
    private LocalDate hireDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Driver.DriverStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "pay_scheme", nullable = false, length = 25)
    private PayScheme payScheme;

    @Column(name = "fixed_salary")
    private Long fixedSalary;

    @Column(name = "commission_bp")
    private Integer commissionBp;

    @Column(name = "daily_target")
    private Long dailyTarget;

    @Column(name = "deposit_agreed")
    private Long depositAgreed;

    @Column(name = "cnss_subject", nullable = false)
    private boolean cnssSubject;

    @Column(name = "cnss_number", length = 30)
    private String cnssNumber;

    @Column(name = "its_subject", nullable = false)
    private boolean itsSubject;

    @Enumerated(EnumType.STRING)
    @Column(name = "marital_status", length = 10)
    private MaritalStatus maritalStatus;

    @Column(name = "dependent_children")
    private Integer dependentChildren;

    @Column(length = 1000)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DriverEntity() {
    }

    public DriverEntity(long organisationId, Instant now) {
        this.organisationId = organisationId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    @Override
    public Driver toDomain(CurrencyUnit currency) {
        return new Driver(id, version, lastName, firstName, phone, address, idNumber, hireDate, status, payScheme,
                Inputs.money(fixedSalary, currency), Inputs.ofBasisPoints(commissionBp),
                Inputs.money(dailyTarget, currency), Inputs.money(depositAgreed, currency), cnssSubject, cnssNumber,
                itsSubject, maritalStatus, dependentChildren, notes);
    }

    @Override
    public void apply(Driver d, Instant now) {
        lastName = d.lastName();
        firstName = d.firstName();
        phone = d.phone();
        address = d.address();
        idNumber = d.idNumber();
        hireDate = d.hireDate();
        status = d.status();
        payScheme = d.payScheme();
        fixedSalary = Inputs.minor(d.fixedSalary());
        commissionBp = Inputs.basisPoints(d.commissionRate());
        dailyTarget = Inputs.minor(d.dailyTarget());
        depositAgreed = Inputs.minor(d.depositAgreed());
        cnssSubject = d.cnssSubject();
        cnssNumber = d.cnssNumber();
        itsSubject = d.itsSubject();
        maritalStatus = d.maritalStatus();
        dependentChildren = d.dependentChildren();
        notes = d.notes();
        updatedAt = now;
    }

    @Override
    public Long getId() { return id; }
    @Override
    public Long getOrganisationId() { return organisationId; }
    @Override
    public long getVersion() { return version; }
    public Driver.DriverStatus getStatus() { return status; }
    public String getLastName() { return lastName; }
    public String getFirstName() { return firstName; }
    public String getPhone() { return phone; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    /** « MBEMBA Jean ». */
    public String displayName() {
        return lastName + " " + firstName;
    }
}
