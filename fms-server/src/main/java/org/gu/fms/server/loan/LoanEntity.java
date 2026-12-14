package org.gu.fms.server.loan;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.loan.Loan;
import org.gu.fms.domain.loan.LoanFrequency;
import org.gu.fms.domain.loan.LoanStatus;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.server.platform.crud.Inputs;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Persistence of a {@link Loan}; its financed vehicles are {@link LoanVehicleEntity} rows. */
@Entity
@Table(name = "loan")
public class LoanEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(nullable = false, length = 80)
    private String lender;

    @Column(length = 60)
    private String reference;

    @Column(length = 200)
    private String purpose;

    @Column(nullable = false)
    private long principal;

    @Column(name = "annual_rate_bp", nullable = false)
    private int annualRateBp;

    @Column(name = "term_count", nullable = false)
    private int termCount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private LoanFrequency frequency;

    @Column(name = "first_due_date", nullable = false)
    private LocalDate firstDueDate;

    @Column(name = "insurance_per_instalment", nullable = false)
    private long insurancePerInstalment;

    @Column(name = "bank_instalment")
    private Long bankInstalment;

    @Column(name = "upfront_fees", nullable = false)
    private long upfrontFees;

    @Column(name = "fees_transaction_id")
    private Long feesTransactionId;

    @Column(name = "disbursement_date")
    private LocalDate disbursementDate;

    @Column(name = "disbursement_account_id")
    private Long disbursementAccountId;

    @Column(name = "disbursement_transaction_id")
    private Long disbursementTransactionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private LoanStatus status;

    @Column(name = "cancel_reason", length = 300)
    private String cancelReason;

    @Column(length = 1000)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected LoanEntity() {
    }

    public LoanEntity(long organisationId, Instant now) {
        this.organisationId = organisationId;
        this.status = LoanStatus.ACTIVE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Copies the terms, the disbursement and the notes of {@code l} (not its status nor its posted entry). */
    public void apply(Loan l, Instant now) {
        lender = l.lender();
        reference = l.reference();
        purpose = l.purpose();
        principal = l.principal().minor();
        annualRateBp = Inputs.basisPoints(l.annualRate());
        termCount = l.termCount();
        frequency = l.frequency();
        firstDueDate = l.firstDueDate();
        insurancePerInstalment = l.insurancePerInstalment() == null ? 0 : l.insurancePerInstalment().minor();
        bankInstalment = Inputs.minor(l.bankInstalment());
        upfrontFees = l.upfrontFees() == null ? 0 : l.upfrontFees().minor();
        disbursementDate = l.disbursementDate();
        disbursementAccountId = l.disbursementAccountId();
        notes = l.notes();
        updatedAt = now;
    }

    public void linkDisbursement(long transactionId, Long feesTransaction, Instant now) {
        disbursementTransactionId = transactionId;
        feesTransactionId = feesTransaction;
        updatedAt = now;
    }

    public void setStatus(LoanStatus newStatus, String reason, Instant now) {
        status = newStatus;
        cancelReason = reason;
        updatedAt = now;
    }

    public Loan toDomain(CurrencyUnit currency, List<Long> vehicleIds) {
        return new Loan(id, version, lender, reference, purpose, Money.of(principal, currency),
                Inputs.ofBasisPoints(annualRateBp), termCount, frequency, firstDueDate,
                Money.of(insurancePerInstalment, currency), Inputs.money(bankInstalment, currency), Money.of(upfrontFees, currency), disbursementDate,
                disbursementAccountId, disbursementTransactionId, status, cancelReason, notes, vehicleIds);
    }

    public Long getId() { return id; }
    public Long getOrganisationId() { return organisationId; }
    public long getVersion() { return version; }
    public LoanStatus getStatus() { return status; }
    public long getPrincipal() { return principal; }
    public Long getDisbursementTransactionId() { return disbursementTransactionId; }
    public Long getFeesTransactionId() { return feesTransactionId; }
    public String getLender() { return lender; }
    public String getReference() { return reference; }
}
