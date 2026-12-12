package org.gu.fms.server.employee;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.driver.MaritalStatus;
import org.gu.fms.domain.employee.Employee;
import org.gu.fms.domain.employee.EmployeeStatus;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.crud.TenantEntity;

import java.time.Instant;
import java.time.LocalDate;

/** Persistence of the domain {@link Employee}; the service applies {@code EmployeeRules}. */
@Entity
@Table(name = "employee")
public class EmployeeEntity implements TenantEntity<Employee> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(name = "last_name", nullable = false, length = 60)
    private String lastName;

    @Column(name = "first_name", length = 60)
    private String firstName;

    @Column(name = "job_title", nullable = false, length = 60)
    private String jobTitle;

    @Column(length = 30)
    private String phone;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "hire_date", nullable = false)
    private LocalDate hireDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private EmployeeStatus status;

    @Column(name = "monthly_salary", nullable = false)
    private long monthlySalary;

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

    protected EmployeeEntity() {
    }

    public EmployeeEntity(long organisationId, Instant now) {
        this.organisationId = organisationId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    @Override
    public Employee toDomain(CurrencyUnit currency) {
        return new Employee(id, version, lastName, firstName, jobTitle, phone, userId, hireDate, endDate, status,
                Inputs.money(monthlySalary, currency), cnssSubject, cnssNumber, itsSubject, maritalStatus,
                dependentChildren, notes);
    }

    @Override
    public void apply(Employee e, Instant now) {
        lastName = e.lastName();
        firstName = e.firstName();
        jobTitle = e.jobTitle();
        phone = e.phone();
        userId = e.userId();
        hireDate = e.hireDate();
        endDate = e.endDate();
        status = e.status();
        monthlySalary = e.monthlySalary().minor();
        cnssSubject = e.cnssSubject();
        cnssNumber = e.cnssNumber();
        itsSubject = e.itsSubject();
        maritalStatus = e.maritalStatus();
        dependentChildren = e.dependentChildren();
        notes = e.notes();
        updatedAt = now;
    }

    @Override
    public Long getId() { return id; }

    @Override
    public long getVersion() { return version; }

    @Override
    public Long getOrganisationId() { return organisationId; }

    public Long getUserId() { return userId; }

    public EmployeeStatus getStatus() { return status; }

    public long getMonthlySalary() { return monthlySalary; }

    public Instant getCreatedAt() { return createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
}
