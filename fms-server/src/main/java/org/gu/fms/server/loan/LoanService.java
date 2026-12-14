package org.gu.fms.server.loan;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.finance.FinancialTransaction;
import org.gu.fms.domain.finance.SystemCategory;
import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.domain.finance.TransactionSource;
import org.gu.fms.domain.loan.*;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.server.finance.*;
import org.gu.fms.server.fund.FundChoice;
import org.gu.fms.server.loan.api.*;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.crud.DisplayFormats;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.error.StaleDataException;
import org.gu.fms.server.settings.FleetPreferencesService;
import org.gu.fms.server.settings.ModuleArea;
import org.gu.fms.server.settings.OperationsSettingsService;
import org.gu.fms.server.settings.SettingsAccess;
import org.gu.fms.server.vehicle.VehicleEntity;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Loans (desktop LoanService, ADR desktop-004 §3 and desktop-005 #9, ADR SaaS-007): schedule, disbursement, payment of
 * the instalments, opening entries of a loan already running at the start date.
 * <ul>
 *   <li>until an instalment is paid, the terms can be corrected and the schedule is rebuilt;</li>
 *   <li>a paid instalment gives up to three linked outflows: principal (financing), interest and insurance
 *       (financial charges) — repaid principal is never an operating expense;</li>
 *   <li>instalments are paid in order; a payment is reversed (the latest first), the instalment is due again;</li>
 *   <li>a loan without paid instalment is cancelled with a reason: its disbursement is reversed;</li>
 *   <li>loan already running at the start date: funds disbursed before (no disbursement account, they are in the
 *       opening balances); instalments paid before the start are taken over "settled before the start", without
 *       any transaction.</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class LoanService implements ReversalHandler {

    static final String AUDIT_TYPE = "loan";
    static final String INSTALMENT_AUDIT_TYPE = "loan_instalment";

    private final LoanRepository loans;
    private final LoanVehicleRepository loanVehicles;
    private final LoanInstalmentRepository instalments;
    private final VehicleRepository vehicles;
    private final FinancialAccountRepository accounts;
    private final Ledger ledger;
    private final TreasuryNames names;
    private final OperationsSettingsService operations;
    private final FleetPreferencesService preferences;
    private final OrganizationService organisations;
    private final SettingsAccess access;
    private final AuditLog audit;
    private final Clock clock;

    public LoanService(LoanRepository loans, LoanVehicleRepository loanVehicles, LoanInstalmentRepository instalments,
                       VehicleRepository vehicles, FinancialAccountRepository accounts, Ledger ledger,
                       TreasuryNames names, OperationsSettingsService operations, FleetPreferencesService preferences,
                       OrganizationService organisations, SettingsAccess access, AuditLog audit, Clock clock) {
        this.loans = loans;
        this.loanVehicles = loanVehicles;
        this.instalments = instalments;
        this.vehicles = vehicles;
        this.accounts = accounts;
        this.ledger = ledger;
        this.names = names;
        this.operations = operations;
        this.preferences = preferences;
        this.organisations = organisations;
        this.access = access;
        this.audit = audit;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ reading

    public LoansView list() {
        OrganizationEntity org = organisations.current();
        LocalDate today = organisations.today(org);
        long alertDays = preferences.current().loanAlertDays();
        Map<Long, List<Long>> vehiclesByLoan = vehicleIds(org);
        Map<Long, List<LoanInstalmentEntity>> byLoan = instalments.findByOrganisationIdOrderByLoanIdAscSeqAsc(
                org.getId()).stream().collect(Collectors.groupingBy(LoanInstalmentEntity::getLoanId));
        Context c = context(org);
        List<LoanView> rows = new ArrayList<>();
        int active = 0;
        long outstanding = 0;
        int overdue = 0;
        long overdueAmount = 0;
        int soon = 0;
        long soonAmount = 0;
        for (LoanEntity e : loans.findByOrganisationIdOrderByIdDesc(org.getId())) {
            List<LoanInstalmentEntity> schedule = byLoan.getOrDefault(e.getId(), List.of());
            LoanView v = view(c, e, vehiclesByLoan.getOrDefault(e.getId(), List.of()), schedule, false);
            rows.add(v);
            if (e.getStatus() != LoanStatus.ACTIVE) {
                continue;
            }
            active++;
            outstanding += v.outstanding();
            overdue += v.overdueCount();
            overdueAmount += v.overdueAmount();
            for (LoanInstalmentEntity i : schedule) {
                if (i.getStatus() == InstalmentStatus.DUE && !i.getDueDate().isBefore(today)
                        && !i.getDueDate().isAfter(today.plusDays(alertDays))) {
                    soon++;
                    soonAmount += i.getTotal();
                }
            }
        }
        return new LoansView(rows, active, outstanding, overdue, overdueAmount, soon, soonAmount, alertDays,
                org.getCurrency());
    }

    public LoanView get(long id) {
        OrganizationEntity org = organisations.current();
        LoanEntity e = find(org, id);
        return view(context(org), e, vehicleIds(org).getOrDefault(id, List.of()), schedule(org, id), true);
    }

    /** Schedule of the terms being typed; nothing is recorded. */
    public SchedulePreview preview(LoanRequest r) {
        OrganizationEntity org = organisations.current();
        Loan loan = LoanRules.normalize(toDomain(org, null, r));
        ValidationException.throwIfAny(LoanRules.validate(loan));
        LoanSchedule.Result result = LoanRules.schedule(loan);
        List<SchedulePreview.Line> lines = result.lines().stream().map(l -> new SchedulePreview.Line(l.seq(),
                l.dueDate(), l.principal(), l.interest(), l.insurance(), l.total(), l.balanceAfter())).toList();
        long insurance = loan.insurancePerInstalment() == null ? 0 : loan.insurancePerInstalment().minor();
        long fees = loan.upfrontFees() == null ? 0 : loan.upfrontFees().minor();
        return new SchedulePreview(fees, loan.receivedMinor(), result.annuity(), insurance, result.annuity() + insurance,
                lines.getLast().total(), result.totalInterest(), result.totalInsurance(),
                result.totalPaid(), result.bankOverride() ? result.annualRatePercent() : null, lines,
                org.getCurrency());
    }

    // ------------------------------------------------------------------ recording

    @Transactional
    public LoanView create(LoanRequest r) {
        access.requireEdit(ModuleArea.LOANS);
        OrganizationEntity org = organisations.current();
        Loan loan = LoanRules.normalize(toDomain(org, null, r));
        List<FieldError> errors = new ArrayList<>(LoanRules.validate(loan));
        checkReferences(org, loan, null, errors);
        ValidationException.throwIfAny(errors);
        Instant now = clock.instant();
        LoanEntity e = new LoanEntity(org.getId(), now);
        e.apply(loan, now);
        e = loans.saveAndFlush(e);
        writeVehicles(org, e.getId(), loan.vehicleIds());
        Loan saved = e.toDomain(org.currencyUnit(), loan.vehicleIds());
        writeSchedule(org, saved);
        audit.created(AUDIT_TYPE, e.getId(), snapshot(saved));
        postDisbursement(org, e, saved);
        return get(e.getId());
    }

    @Transactional
    public LoanView update(long id, LoanRequest r) {
        access.requireEdit(ModuleArea.LOANS);
        OrganizationEntity org = organisations.current();
        LoanEntity e = find(org, id);
        if (r.version() != null && r.version() != e.getVersion()) {
            throw new StaleDataException(AUDIT_TYPE, id, r.version());
        }
        Loan before = e.toDomain(org.currencyUnit(), vehicleIds(org).getOrDefault(id, List.of()));
        Loan loan = LoanRules.normalize(toDomain(org, before, r));
        List<FieldError> errors = new ArrayList<>(LoanRules.validate(loan));
        checkReferences(org, loan, before, errors);
        if (before.status() != LoanStatus.ACTIVE && (LoanRules.termsChanged(before, loan)
                || LoanRules.disbursementChanged(before, loan))) {
            errors.add(FieldError.of(null, "loan.closedLocked"));
        }
        boolean locked = schedule(org, id).stream().anyMatch(i -> i.getStatus() == InstalmentStatus.PAID
                || i.getStatus() == InstalmentStatus.SETTLED_BEFORE_START);
        if (LoanRules.termsChanged(before, loan) && locked) {
            errors.add(FieldError.of(null, "loan.termsLocked"));
        }
        if (LoanRules.disbursementChanged(before, loan) && before.disbursementTransactionId() != null) {
            errors.add(FieldError.of("disbursementAccountId", "loan.disbursementLocked"));
        }
        ValidationException.throwIfAny(errors);
        Instant now = clock.instant();
        e.apply(loan, now);
        loans.saveAndFlush(e);
        loanVehicles.deleteByIdLoanId(id);
        loanVehicles.flush();
        writeVehicles(org, id, loan.vehicleIds());
        Loan saved = e.toDomain(org.currencyUnit(), loan.vehicleIds());
        if (LoanRules.termsChanged(before, saved)) {
            instalments.deleteAll(schedule(org, id));
            instalments.flush();
            writeSchedule(org, saved);
        }
        audit.updated(AUDIT_TYPE, id, snapshot(before), snapshot(saved), null);
        postDisbursement(org, e, saved);
        return get(id);
    }

    private void checkReferences(OrganizationEntity org, Loan loan, Loan before, List<FieldError> errors) {
        for (Long v : loan.vehicleIds()) {
            if (vehicles.findByIdAndOrganisationId(v, org.getId()).isEmpty()) {
                errors.add(FieldError.of("vehicleIds", "loan.vehicleUnknown"));
                break;
            }
        }
        if (loan.disbursementAccountId() != null
                && accounts.findByIdAndOrganisationId(loan.disbursementAccountId(), org.getId()).isEmpty()) {
            errors.add(FieldError.of("disbursementAccountId", "loan.accountUnknown"));
        }
        LocalDate start = operations.current().startDate();
        boolean notPosted = before == null || before.disbursementTransactionId() == null;
        if (notPosted && start != null && loan.disbursementAccountId() != null && loan.disbursementDate() != null
                && loan.disbursementDate().isBefore(start)) {
            errors.add(FieldError.of("disbursementAccountId", "loan.disbursementBeforeStart",
                    DisplayFormats.date(start)));
        }
    }

    private void writeVehicles(OrganizationEntity org, long loanId, List<Long> ids) {
        loanVehicles.saveAllAndFlush(ids.stream().map(v -> new LoanVehicleEntity(org.getId(), loanId, v)).toList());
    }

    private void writeSchedule(OrganizationEntity org, Loan loan) {
        CurrencyUnit currency = org.currencyUnit();
        Instant now = clock.instant();
        List<LoanInstalmentEntity> rows = new ArrayList<>();
        for (LoanSchedule.Line line : LoanRules.schedule(loan).lines()) {
            rows.add(new LoanInstalmentEntity(org.getId(), new LoanInstalment(null, 0, loan.id(), line.seq(),
                    line.dueDate(), Money.of(line.principal(), currency), Money.of(line.interest(), currency),
                    Money.of(line.insurance(), currency), Money.of(line.total(), currency),
                    Money.of(line.balanceAfter(), currency), InstalmentStatus.DUE, null, null, null, null, null), now));
        }
        instalments.saveAllAndFlush(rows);
    }

    /**
     * Funds received on an account, once, at the disbursement date: inflow "Loan received" (financing) of the whole
     * principal, then the outflow of the fees and insurance withheld by the bank (financial charge), if any — the
     * account ends up with principal − fees, and the debt stays the principal (ADR SaaS-011).
     */
    private void postDisbursement(OrganizationEntity org, LoanEntity e, Loan loan) {
        if (loan.disbursementAccountId() == null || e.getDisbursementTransactionId() != null) {
            return;
        }
        FinancialTransactionEntity t = ledger.post(org, new FinancialTransaction(null, 0, loan.disbursementDate(),
                null, TransactionDirection.INFLOW, ledger.system(org, SystemCategory.LOAN_DISBURSEMENT).getId(), null,
                loan.disbursementAccountId(), loan.principal(), singleVehicle(loan), null,
                "Déblocage — " + loan.label(), loan.reference(), TransactionSource.LOAN_DISBURSEMENT, e.getId(), null,
                null, null));
        Long fees = null;
        if (loan.upfrontFees() != null && loan.upfrontFees().isPositive()) {
            fees = ledger.post(org, new FinancialTransaction(null, 0, loan.disbursementDate(), null,
                    TransactionDirection.OUTFLOW, ledger.system(org, SystemCategory.LOAN_FEES).getId(), null,
                    loan.disbursementAccountId(), loan.upfrontFees(), singleVehicle(loan), null,
                    "Frais et assurance retenus au déblocage — " + loan.label(), loan.reference(),
                    TransactionSource.LOAN_DISBURSEMENT, e.getId(), null, null, null)).getId();
        }
        e.linkDisbursement(t.getId(), fees, clock.instant());
        loans.saveAndFlush(e);
    }

    private static Long singleVehicle(Loan loan) {
        return loan.vehicleIds().size() == 1 ? loan.vehicleIds().getFirst() : null;
    }

    // ------------------------------------------------------------------ instalments

    /** Pays an instalment from an account: principal, interest and insurance go out at the payment date, in order. */
    @Transactional
    public LoanView pay(long instalmentId, InstalmentPaymentRequest r) {
        access.requireEdit(ModuleArea.TREASURY);
        OrganizationEntity org = organisations.current();
        List<FieldError> errors = new ArrayList<>();
        TextRules.required(errors, "accountId", r.accountId());
        TextRules.required(errors, "date", r.date());
        ValidationException.throwIfAny(errors);
        LoanInstalmentEntity entity = instalment(org, instalmentId);
        LoanEntity loanEntity = find(org, entity.getLoanId());
        Loan loan = loanEntity.toDomain(org.currencyUnit(), vehicleIds(org).getOrDefault(loanEntity.getId(), List.of()));
        LoanInstalment i = entity.toDomain(org.currencyUnit());
        if (loan.status() != LoanStatus.ACTIVE || i.status() != InstalmentStatus.DUE) {
            throw ValidationException.of(FieldError.of(null, "loan.instalmentNotDue"));
        }
        if (schedule(org, loan.id()).stream().anyMatch(o -> o.getSeq() < i.seq()
                && o.getStatus() == InstalmentStatus.DUE)) {
            throw ValidationException.of(FieldError.of(null, "loan.payInOrder"));
        }
        String label = "Échéance " + i.seq() + "/" + loan.termCount() + " — " + loan.label();
        String reference = TextRules.normalizeSpaces(r.reference());
        Long vehicle = singleVehicle(loan);
        // funds (advanced loans): paid by the loan's fund, or by the owners when he says so — never by another
        Long fund = Boolean.TRUE.equals(r.fromOwner()) ? FundChoice.OWNER : null;
        Long principalTx = FundChoice.with(fund, () -> post(org, SystemCategory.LOAN_PRINCIPAL, i.principal(), r,
                vehicle, label, reference, i));
        Long interestTx = FundChoice.with(fund, () -> post(org, SystemCategory.LOAN_INTEREST, i.interest(), r,
                vehicle, label, reference, i));
        Long insuranceTx = FundChoice.with(fund, () -> post(org, SystemCategory.LOAN_INSURANCE, i.insurance(), r,
                vehicle, label, reference, i));
        entity.apply(i.paid(r.date(), r.accountId(), principalTx, interestTx, insuranceTx), clock.instant());
        instalments.saveAndFlush(entity);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("loan", loan.id());
        details.put("seq", i.seq());
        details.put("total", i.total().minor());
        details.put("account", r.accountId());
        details.put("date", r.date().toString());
        audit.updated(INSTALMENT_AUDIT_TYPE, i.id(), Map.of("status", InstalmentStatus.DUE.name()), details, reference);
        if (schedule(org, loan.id()).stream().noneMatch(o -> o.getStatus() == InstalmentStatus.DUE)) {
            loanEntity.setStatus(LoanStatus.REPAID, null, clock.instant());
            loans.saveAndFlush(loanEntity);
            audit.updated(AUDIT_TYPE, loan.id(), Map.of("status", LoanStatus.ACTIVE.name()),
                    Map.of("status", LoanStatus.REPAID.name()), null);
        }
        return get(loan.id());
    }

    private Long post(OrganizationEntity org, SystemCategory category, Money amount, InstalmentPaymentRequest r,
                      Long vehicle, String label, String reference, LoanInstalment i) {
        if (amount == null || !amount.isPositive()) {
            return null;
        }
        return ledger.post(org, new FinancialTransaction(null, 0, r.date(), null, TransactionDirection.OUTFLOW,
                ledger.system(org, category).getId(), null, r.accountId(), amount, vehicle, null, label, reference,
                TransactionSource.LOAN, i.id(), null, null, null)).getId();
    }

    /**
     * Reverses the payment of an instalment (its three outflows) today; the instalment is due again. Only the latest
     * payment of a loan is reversed. Returns the reversal of {@code transactionId} when given.
     */
    @Transactional
    public FinancialTransactionEntity reversePayment(OrganizationEntity org, long instalmentId, String reason,
                                                     Long transactionId) {
        access.requireEdit(ModuleArea.TREASURY_CONTROL);
        LoanInstalmentEntity entity = instalment(org, instalmentId);
        LoanInstalment i = entity.toDomain(org.currencyUnit());
        if (i.status() != InstalmentStatus.PAID) {
            throw ValidationException.of(FieldError.of(null, "loan.instalmentNotPaid"));
        }
        LoanEntity loanEntity = find(org, i.loanId());
        if (schedule(org, i.loanId()).stream().anyMatch(o -> o.getSeq() > i.seq()
                && o.getStatus() == InstalmentStatus.PAID)) {
            throw ValidationException.of(FieldError.of(null, "loan.reverseLatestFirst"));
        }
        LocalDate today = organisations.today(org);
        FinancialTransactionEntity wanted = null;
        for (Long id : new Long[] {i.principalTxId(), i.interestTxId(), i.insuranceTxId()}) {
            if (id != null) {
                FinancialTransactionEntity reversal = ledger.reverse(org, id, reason, today);
                if (wanted == null || Objects.equals(id, transactionId)) {
                    wanted = reversal;
                }
            }
        }
        entity.apply(i.unpaid(), clock.instant());
        instalments.saveAndFlush(entity);
        if (loanEntity.getStatus() == LoanStatus.REPAID) {
            loanEntity.setStatus(LoanStatus.ACTIVE, null, clock.instant());
            loans.saveAndFlush(loanEntity);
        }
        audit.updated(INSTALMENT_AUDIT_TYPE, i.id(), Map.of("status", InstalmentStatus.PAID.name()),
                Map.of("status", InstalmentStatus.DUE.name(), "loan", i.loanId(), "seq", i.seq()), reason);
        return wanted;
    }

    @Transactional
    public LoanView reversePayment(long instalmentId, String reasonInput) {
        OrganizationEntity org = organisations.current();
        String reason = reason(reasonInput, "transaction.reversal.reasonRequired");
        LoanInstalmentEntity entity = instalment(org, instalmentId);
        reversePayment(org, instalmentId, reason, null);
        return get(entity.getLoanId());
    }

    @Override
    public Set<TransactionSource> sources() {
        return Set.of(TransactionSource.LOAN);
    }

    /** From the Transactions screen: reversing one outflow of an instalment reverses the whole instalment. */
    @Override
    @Transactional
    public FinancialTransactionEntity reverse(OrganizationEntity org, FinancialTransactionEntity original,
                                              String reason) {
        return reversePayment(org, original.getSourceId(), reason, original.getId());
    }

    // ------------------------------------------------------------------ loan already running at the start date

    /**
     * Opening entry (owner): the instalments still due up to number {@code upToSeq} were paid before the start date.
     * No transaction: the money went out before the start. All must be due before the start date.
     */
    @Transactional
    public LoanView settleBeforeStart(long loanId, Integer upToSeq) {
        access.requireEdit(ModuleArea.TREASURY_CONTROL);
        OrganizationEntity org = organisations.current();
        LocalDate start = operations.current().startDate();
        if (start == null) {
            throw ValidationException.of(FieldError.of(null, "opening.noStartDate"));
        }
        if (upToSeq == null) {
            throw ValidationException.of(FieldError.of("upToSeq", "validation.required"));
        }
        LoanEntity loanEntity = find(org, loanId);
        if (loanEntity.getStatus() != LoanStatus.ACTIVE) {
            throw ValidationException.of(FieldError.of(null, "loan.closedLocked"));
        }
        List<LoanInstalmentEntity> chosen = schedule(org, loanId).stream()
                .filter(i -> i.getSeq() <= upToSeq && i.getStatus() == InstalmentStatus.DUE).toList();
        if (chosen.isEmpty()) {
            throw ValidationException.of(FieldError.of("upToSeq", "loan.settle.none"));
        }
        for (LoanInstalmentEntity i : chosen) {
            if (!i.getDueDate().isBefore(start)) {
                throw ValidationException.of(FieldError.of("upToSeq", "loan.settle.notBeforeStart", i.getSeq(),
                        DisplayFormats.date(i.getDueDate()), DisplayFormats.date(start)));
            }
        }
        Instant now = clock.instant();
        for (LoanInstalmentEntity i : chosen) {
            i.apply(i.toDomain(org.currencyUnit()).settledBeforeStart(), now);
        }
        instalments.saveAllAndFlush(chosen);
        audit.updated(INSTALMENT_AUDIT_TYPE, loanId, Map.of(), Map.of("loan", loanId, "settledBeforeStart",
                chosen.stream().map(LoanInstalmentEntity::getSeq).toList()), null);
        if (schedule(org, loanId).stream().noneMatch(o -> o.getStatus() == InstalmentStatus.DUE)) {
            loanEntity.setStatus(LoanStatus.REPAID, null, now);
            loans.saveAndFlush(loanEntity);
        }
        return get(loanId);
    }

    /** Undoes the opening entry (owner, reason): refused once a later instalment was paid in FMS. */
    @Transactional
    public LoanView undoSettlements(long loanId, String reasonInput) {
        access.requireEdit(ModuleArea.TREASURY_CONTROL);
        OrganizationEntity org = organisations.current();
        String reason = reason(reasonInput, "transaction.reversal.reasonRequired");
        LoanEntity loanEntity = find(org, loanId);
        if (loanEntity.getStatus() == LoanStatus.CANCELLED) {
            throw ValidationException.of(FieldError.of(null, "loan.closedLocked"));
        }
        List<LoanInstalmentEntity> all = schedule(org, loanId);
        List<LoanInstalmentEntity> settled = all.stream()
                .filter(i -> i.getStatus() == InstalmentStatus.SETTLED_BEFORE_START).toList();
        if (settled.isEmpty()) {
            throw ValidationException.of(FieldError.of(null, "loan.settle.nothingToUndo"));
        }
        int first = settled.getFirst().getSeq();
        if (all.stream().anyMatch(o -> o.getStatus() == InstalmentStatus.PAID && o.getSeq() > first)) {
            throw ValidationException.of(FieldError.of(null, "loan.settle.paidAfter"));
        }
        Instant now = clock.instant();
        for (LoanInstalmentEntity i : settled) {
            i.apply(i.toDomain(org.currencyUnit()).unpaid(), now);
        }
        instalments.saveAllAndFlush(settled);
        if (loanEntity.getStatus() == LoanStatus.REPAID) {
            loanEntity.setStatus(LoanStatus.ACTIVE, null, now);
            loans.saveAndFlush(loanEntity);
        }
        audit.updated(INSTALMENT_AUDIT_TYPE, loanId, Map.of("settledBeforeStart",
                settled.stream().map(LoanInstalmentEntity::getSeq).toList()), Map.of("loan", loanId), reason);
        return get(loanId);
    }

    /** Cancels a loan recorded by mistake or never disbursed (owner): no instalment may be paid or settled. */
    @Transactional
    public LoanView cancel(long loanId, String reasonInput) {
        access.requireEdit(ModuleArea.TREASURY_CONTROL);
        OrganizationEntity org = organisations.current();
        String reason = reason(reasonInput, "loan.cancel.reasonRequired");
        LoanEntity loanEntity = find(org, loanId);
        if (loanEntity.getStatus() == LoanStatus.CANCELLED) {
            throw ValidationException.of(FieldError.of(null, "loan.alreadyCancelled"));
        }
        List<LoanInstalmentEntity> all = schedule(org, loanId);
        if (all.stream().anyMatch(i -> i.getStatus() == InstalmentStatus.PAID
                || i.getStatus() == InstalmentStatus.SETTLED_BEFORE_START)) {
            throw ValidationException.of(FieldError.of(null, "loan.cancelHasPayments"));
        }
        if (loanEntity.getFeesTransactionId() != null) {
            ledger.reverse(org, loanEntity.getFeesTransactionId(), reason, organisations.today(org));
        }
        if (loanEntity.getDisbursementTransactionId() != null) {
            ledger.reverse(org, loanEntity.getDisbursementTransactionId(), reason, organisations.today(org));
        }
        Instant now = clock.instant();
        for (LoanInstalmentEntity i : all) {
            LoanInstalment d = i.toDomain(org.currencyUnit());
            i.apply(new LoanInstalment(d.id(), d.version(), d.loanId(), d.seq(), d.dueDate(), d.principal(),
                    d.interest(), d.insurance(), d.total(), d.balanceAfter(), InstalmentStatus.CANCELLED, null, null,
                    null, null, null), now);
        }
        instalments.saveAllAndFlush(all);
        loanEntity.setStatus(LoanStatus.CANCELLED, reason, now);
        loans.saveAndFlush(loanEntity);
        audit.updated(AUDIT_TYPE, loanId, Map.of("status", LoanStatus.ACTIVE.name()),
                Map.of("status", LoanStatus.CANCELLED.name()), reason);
        return get(loanId);
    }

    // ------------------------------------------------------------------ figures

    /** Principal still owed: principal minus the principal of the instalments paid or settled before the start. */
    static long outstanding(LoanStatus status, long principal, List<LoanInstalment> schedule) {
        if (status != LoanStatus.ACTIVE) {
            return 0;
        }
        long repaid = schedule.stream().filter(LoanInstalment::isSettled).mapToLong(i -> i.principal().minor()).sum();
        return principal - repaid;
    }

    private record Context(OrganizationEntity org, LocalDate today, LocalDate start, TreasuryNames.Names names,
                           Map<Long, String> registrations) {
    }

    private Context context(OrganizationEntity org) {
        Map<Long, String> registrations = vehicles.findByOrganisationIdOrderByRegistrationAsc(org.getId()).stream()
                .collect(Collectors.toMap(VehicleEntity::getId, VehicleEntity::getRegistration));
        return new Context(org, organisations.today(org), operations.current().startDate(), names.load(org.getId()),
                registrations);
    }

    private LoanView view(Context c, LoanEntity e, List<Long> vehicleIds, List<LoanInstalmentEntity> rows,
                          boolean detail) {
        CurrencyUnit currency = c.org().currencyUnit();
        Loan loan = e.toDomain(currency, vehicleIds);
        List<LoanInstalment> schedule = rows.stream().map(r -> r.toDomain(currency)).toList();
        int paid = 0;
        int settled = 0;
        int due = 0;
        int overdue = 0;
        long overdueAmount = 0;
        int settleable = 0;
        LoanInstalment next = null;
        long interest = 0;
        long insurance = 0;
        for (LoanInstalment i : schedule) {
            interest += i.interest().minor();
            insurance += i.insurance().minor();
            switch (i.status()) {
                case PAID -> paid++;
                case SETTLED_BEFORE_START -> settled++;
                case DUE -> {
                    due++;
                    if (next == null) {
                        next = i;
                    }
                    if (loan.status() == LoanStatus.ACTIVE && i.isOverdue(c.today())) {
                        overdue++;
                        overdueAmount += i.total().minor();
                    }
                    if (c.start() != null && i.dueDate().isBefore(c.start())) {
                        settleable++;
                    }
                }
                default -> {
                }
            }
        }
        LoanInstalment first = schedule.isEmpty() ? null : schedule.getFirst();
        BigDecimal implied = null;
        if (loan.bankInstalment() != null) {
            try {
                implied = LoanRules.schedule(loan).annualRatePercent();
            } catch (IllegalArgumentException | ArithmeticException ex) {
                implied = null;
            }
        }
        long annuity = first == null ? 0 : first.principal().minor() + first.interest().minor();
        return new LoanView(loan.id(), e.getVersion(), loan.lender(), loan.reference(), loan.purpose(), loan.label(),
                loan.principal().minor(), loan.annualRate().value(), loan.termCount(), loan.frequency(),
                loan.firstDueDate(), loan.insurancePerInstalment().minor(), Inputs.minor(loan.bankInstalment()),
                loan.upfrontFees().minor(), loan.receivedMinor(), loan.disbursementDate(), loan.disbursementAccountId(),
                loan.disbursementAccountId() == null ? null : c.names().account(loan.disbursementAccountId()),
                loan.disbursementTransactionId(), e.getFeesTransactionId(), loan.status(), loan.cancelReason(), loan.notes(), vehicleIds,
                vehicleIds.stream().map(v -> c.registrations().getOrDefault(v, "#" + v)).toList(), annuity,
                first == null ? 0 : first.total().minor(), implied, interest, insurance, paid, settled, due, overdue,
                overdueAmount, outstanding(loan.status(), loan.principal().minor(), schedule),
                next == null ? null : instalmentView(c, next), paid + settled > 0,
                loan.status() == LoanStatus.ACTIVE ? settleable : 0,
                detail ? schedule.stream().map(i -> instalmentView(c, i)).toList() : List.of(),
                c.org().getCurrency());
    }

    private InstalmentView instalmentView(Context c, LoanInstalment i) {
        return new InstalmentView(i.id(), i.seq(), i.dueDate(), i.principal().minor(), i.interest().minor(),
                i.insurance().minor(), i.total().minor(), i.balanceAfter().minor(), i.status(),
                i.isOverdue(c.today()), i.paidOn(), i.accountId(),
                i.accountId() == null ? null : c.names().account(i.accountId()));
    }

    // ------------------------------------------------------------------ helpers

    private Loan toDomain(OrganizationEntity org, Loan before, LoanRequest r) {
        CurrencyUnit currency = org.currencyUnit();
        return new Loan(before == null ? null : before.id(), r.version() == null ? 0 : r.version(), r.lender(),
                r.reference(), r.purpose(), Inputs.money(r.principal(), currency),
                Inputs.percent("annualRate", r.annualRate()), r.termCount(), r.frequency(), r.firstDueDate(),
                Money.of(r.insurancePerInstalment() == null ? 0 : r.insurancePerInstalment(), currency),
                Inputs.money(r.bankInstalment(), currency),
                Money.of(r.upfrontFees() == null ? 0 : r.upfrontFees(), currency), r.disbursementDate(), r.disbursementAccountId(),
                before == null ? null : before.disbursementTransactionId(),
                before == null ? LoanStatus.ACTIVE : before.status(), before == null ? null : before.cancelReason(),
                r.notes(), r.vehicleIds());
    }

    private Map<Long, List<Long>> vehicleIds(OrganizationEntity org) {
        return loanVehicles.findByOrganisationId(org.getId()).stream().collect(Collectors.groupingBy(
                LoanVehicleEntity::getLoanId, Collectors.mapping(LoanVehicleEntity::getVehicleId, Collectors.toList())));
    }

    private List<LoanInstalmentEntity> schedule(OrganizationEntity org, long loanId) {
        return instalments.findByOrganisationIdAndLoanIdOrderBySeqAsc(org.getId(), loanId);
    }

    private LoanEntity find(OrganizationEntity org, long id) {
        return loans.findByIdAndOrganisationId(id, org.getId())
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "loan.unknown")));
    }

    private LoanInstalmentEntity instalment(OrganizationEntity org, long id) {
        return instalments.findByIdAndOrganisationId(id, org.getId())
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "loan.instalmentUnknown")));
    }

    private static String reason(String input, String requiredKey) {
        String text = TextRules.normalize(input);
        if (text == null) {
            throw ValidationException.of(FieldError.of("reason", requiredKey));
        }
        if (text.length() > 300) {
            throw ValidationException.of(FieldError.of("reason", "validation.maxLength", 300));
        }
        return text;
    }

    static Map<String, Object> snapshot(Loan l) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("lender", l.lender());
        m.put("reference", l.reference());
        m.put("principal", l.principal().minor());
        m.put("annualRateBp", l.annualRate().basisPoints());
        m.put("termCount", l.termCount());
        m.put("frequency", l.frequency() == null ? null : l.frequency().name());
        m.put("firstDueDate", l.firstDueDate() == null ? null : l.firstDueDate().toString());
        m.put("insurance", l.insurancePerInstalment() == null ? 0 : l.insurancePerInstalment().minor());
        m.put("bankInstalment", Inputs.minor(l.bankInstalment()));
        m.put("upfrontFees", l.upfrontFees() == null ? 0 : l.upfrontFees().minor());
        m.put("disbursementAccountId", l.disbursementAccountId());
        m.put("vehicleIds", l.vehicleIds());
        return m;
    }
}