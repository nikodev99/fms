package org.gu.fms.server.fund;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

/**
 * What an envelope is owed (ADR SaaS-010), apart from what it really received (the ALLOCATION entries). Never changed:
 * a correction is a new row.
 */
@Entity
@Table(name = "fund_due")
public class FundDueEntity {

    public static final String SHARE = "SHARE";
    public static final String WITHHOLDING = "WITHHOLDING";
    public static final String REGULARISATION = "REGULARISATION";
    /** What a day did not cover, written off when the next day is validated (mode DAY_DUES, ADR SaaS-014). */
    public static final String WAIVED = "WAIVED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Column(name = "fund_id", nullable = false, updatable = false)
    private Long fundId;

    @Column(name = "due_date", nullable = false, updatable = false)
    private LocalDate date;

    @Column(nullable = false, length = 14, updatable = false)
    private String kind;

    @Column(nullable = false, updatable = false)
    private long amount;

    @Column(nullable = false, length = 40, updatable = false)
    private String basis;

    @Column(name = "allocation_id", updatable = false)
    private Long allocationId;

    @Column(name = "payslip_id", updatable = false)
    private Long payslipId;

    @Column(name = "driver_id", updatable = false)
    private Long driverId;

    @Column(name = "employee_id", updatable = false)
    private Long employeeId;

    /** The loan of a due or a movement of the Emprunts GL (ADR SaaS-012); null otherwise. */
    @Column(name = "loan_id", updatable = false)
    private Long loanId;

    @Column(length = 200, updatable = false)
    private String label;

    @Column(name = "created_by", nullable = false, length = 100, updatable = false)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected FundDueEntity() {
    }

    public FundDueEntity(long organisationId, long fundId, LocalDate date, String kind, long amount, String basis,
                         Long allocationId, Long payslipId, Long driverId, Long employeeId, String label,
                         String createdBy, Instant now) {
        this.organisationId = organisationId;
        this.fundId = fundId;
        this.date = date;
        this.kind = kind;
        this.amount = amount;
        this.basis = basis;
        this.allocationId = allocationId;
        this.payslipId = payslipId;
        this.driverId = driverId;
        this.employeeId = employeeId;
        this.label = label == null || label.length() <= 200 ? label : label.substring(0, 200);
        this.createdBy = createdBy;
        this.createdAt = now;
    }

    public Long getId() { return id; }

    public Long getFundId() { return fundId; }

    public LocalDate getDate() { return date; }

    public String getKind() { return kind; }

    public long getAmount() { return amount; }

    public String getBasis() { return basis; }

    public Long getPayslipId() { return payslipId; }

    public Long getLoanId() { return loanId; }

    /** Attaches the loan, before it is saved (Emprunts GL). */
    public FundDueEntity forLoan(Long loan) {
        this.loanId = loan;
        return this;
    }

    public Long getDriverId() { return driverId; }

    public Long getEmployeeId() { return employeeId; }
}
