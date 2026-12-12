package org.gu.fms.server.payroll;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.driver.PayScheme;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.domain.payroll.Payslip;
import org.gu.fms.domain.payroll.PayslipLine;
import org.gu.fms.domain.payroll.PayslipStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * Persistence of a {@link Payslip}. A draft is rewritten by every calculation; once validated only the status and
 * the payment change (database trigger {@code payslip_frozen}).
 */
@Entity
@Table(name = "payslip")
public class PayslipEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(nullable = false, updatable = false)
    private LocalDate period;

    @Column(name = "driver_id", updatable = false)
    private Long driverId;

    /** The payee when he is an employee (driver_id null then). */
    @Column(name = "employee_id", updatable = false)
    private Long employeeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "pay_scheme", nullable = false, length = 25)
    private PayScheme payScheme;

    @Column(name = "collections_base", nullable = false)
    private long collectionsBase;

    @Column(name = "fixed_part", nullable = false)
    private long fixedPart;

    @Column(nullable = false)
    private long commission;

    @Column(nullable = false)
    private long adjustment;

    @Column(name = "adjustment_reason", length = 300)
    private String adjustmentReason;

    @Column(nullable = false)
    private long gross;

    @Column(name = "employee_contributions", nullable = false)
    private long employeeContributions;

    @Column(nullable = false)
    private long its;

    @Column(name = "its_parts_tenths", nullable = false)
    private int itsPartsTenths;

    @Column(name = "net_before_recoveries", nullable = false)
    private long netBeforeRecoveries;

    @Column(name = "advance_recovered", nullable = false)
    private long advanceRecovered;

    @Column(name = "shortage_recovered", nullable = false)
    private long shortageRecovered;

    @Column(name = "other_debt_recovered", nullable = false)
    private long otherDebtRecovered;

    @Column(name = "recovery_note", length = 300)
    private String recoveryNote;

    @Column(name = "net_payable", nullable = false)
    private long netPayable;

    @Column(name = "employer_charges", nullable = false)
    private long employerCharges;

    @Column(name = "employer_cost", nullable = false)
    private long employerCost;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PayslipStatus status;

    @Column(name = "validated_by", length = 100)
    private String validatedBy;

    @Column(name = "validated_at")
    private Instant validatedAt;

    @Column(name = "paid_date")
    private LocalDate paidDate;

    @Column(name = "account_id")
    private Long accountId;

    @Column(name = "payment_reference", length = 60)
    private String paymentReference;

    @Column(name = "transaction_id")
    private Long transactionId;

    @Column(name = "cancel_reason", length = 300)
    private String cancelReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PayslipEntity() {
    }

    public PayslipEntity(long organisationId, Payslip p, Instant now) {
        this(organisationId, p, null, now);
    }

    /** A payslip of an employee ({@code p.driverId()} null). */
    public PayslipEntity(long organisationId, Payslip p, Long employeeId, Instant now) {
        this.organisationId = organisationId;
        this.period = p.period().atDay(1);
        this.driverId = p.driverId();
        this.employeeId = employeeId;
        this.createdAt = now;
        apply(p, now);
    }

    /** Copies the calculation, the status and the payment of {@code p}. */
    public void apply(Payslip p, Instant now) {
        payScheme = p.payScheme();
        collectionsBase = p.collectionsBase().minor();
        fixedPart = p.fixedPart().minor();
        commission = p.commission().minor();
        adjustment = p.adjustment().minor();
        adjustmentReason = p.adjustmentReason();
        gross = p.gross().minor();
        employeeContributions = p.employeeContributions().minor();
        its = p.its().minor();
        itsPartsTenths = p.itsParts().movePointRight(1).intValueExact();
        netBeforeRecoveries = p.netBeforeRecoveries().minor();
        advanceRecovered = p.advanceRecovered().minor();
        shortageRecovered = p.shortageRecovered().minor();
        otherDebtRecovered = p.otherDebtRecovered().minor();
        recoveryNote = p.recoveryNote();
        netPayable = p.netPayable().minor();
        employerCharges = p.employerCharges().minor();
        employerCost = p.employerCost().minor();
        status = p.status();
        validatedBy = p.validatedBy();
        validatedAt = p.validatedAt();
        paidDate = p.paidDate();
        accountId = p.accountId();
        paymentReference = p.paymentReference();
        transactionId = p.transactionId();
        cancelReason = p.cancelReason();
        updatedAt = now;
    }

    public Payslip toDomain(CurrencyUnit currency, List<PayslipLine> lines) {
        return new Payslip(id, version, YearMonth.from(period), driverId, payScheme, m(collectionsBase, currency),
                m(fixedPart, currency), m(commission, currency), m(adjustment, currency), adjustmentReason,
                m(gross, currency), m(employeeContributions, currency), m(its, currency),
                BigDecimal.valueOf(itsPartsTenths, 1), m(netBeforeRecoveries, currency), m(advanceRecovered, currency),
                m(shortageRecovered, currency), m(otherDebtRecovered, currency), recoveryNote, m(netPayable, currency),
                m(employerCharges, currency), m(employerCost, currency), status, validatedBy, validatedAt, paidDate,
                accountId, paymentReference, transactionId, cancelReason, lines);
    }

    private static Money m(long minor, CurrencyUnit currency) {
        return Money.of(minor, currency);
    }

    public Long getId() { return id; }
    public Long getOrganisationId() { return organisationId; }
    public long getVersion() { return version; }
    public YearMonth getPeriod() { return YearMonth.from(period); }
    public Long getDriverId() { return driverId; }

    public Long getEmployeeId() { return employeeId; }
    public PayslipStatus getStatus() { return status; }
    public long getNetPayable() { return netPayable; }
    public long getGross() { return gross; }
    public long getEmployerCost() { return employerCost; }
    public long getEmployerCharges() { return employerCharges; }
    public long getShortageRecovered() { return shortageRecovered; }
    public long getAdvanceRecovered() { return advanceRecovered; }
    public long getOtherDebtRecovered() { return otherDebtRecovered; }
    public long getEmployeeContributions() { return employeeContributions; }
    public long getIts() { return its; }
    public Long getTransactionId() { return transactionId; }
}
