package org.gu.fms.server.payroll;

import org.gu.fms.domain.collection.*;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.driver.Driver;
import org.gu.fms.domain.finance.*;
import org.gu.fms.domain.loan.*;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.domain.payroll.*;
import org.gu.fms.server.collection.CollectionEntryRepository;
import org.gu.fms.server.collection.DriverLedgerService;
import org.gu.fms.server.driver.DriverEntity;
import org.gu.fms.server.driver.DriverRepository;
import org.gu.fms.server.finance.*;
import org.gu.fms.server.finance.api.TransactionView;
import org.gu.fms.server.loan.api.*;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.payroll.api.*;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.crud.DisplayFormats;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.error.StaleDataException;
import org.gu.fms.server.platform.security.CurrentUser;
import org.gu.fms.server.settings.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Monthly payroll of the drivers (desktop PayrollService, ADR desktop-003 #14-#15, ADR SaaS-007). The calculation is
 * the shared {@link PayrollCalculator}; here: its inputs, the life of a payslip and its financial effects.
 * <ul>
 *   <li>Prepare: a draft per active driver (or driver who paid during the month), from the first month handled in
 *       FMS (first full month after the start date) to the current month.</li>
 *   <li>Draft: adjustment of the gross (with a reason) and recoveries that can only be lowered (with a note);
 *       recomputed at will.</li>
 *   <li>Validate (owner): a control recomputation first; if an amount changed, the updated draft is kept and the
 *       validation refused so that it is reviewed. Otherwise the amounts are fixed and the recoveries posted to the
 *       driver account.</li>
 *   <li>Pay (owner): outflow "Net salaries paid" of the chosen account (payment made outside the application).</li>
 *   <li>Cancel (owner): a draft, or a validated payslip not paid (recoveries given back to the driver account).</li>
 * </ul>
 * Salaries are personal data: the payslips are read by the roles of {@link ModuleArea#PAYROLL} only.
 */
@Service
@Transactional(readOnly = true)
public class PayrollService {

    static final String AUDIT_TYPE = "payslip";

    private final PayslipRepository payslips;
    private final PayslipLineRepository lines;
    private final DriverRepository drivers;
    private final CollectionEntryRepository collections;
    private final PayrollContributionRepository contributions;
    private final ItsBandRepository itsBands;
    private final ItsSettingsService its;
    private final RecoveryPolicyService policy;
    private final OperationsSettingsService operations;
    private final DriverLedgerService driverLedger;
    private final Ledger ledger;
    private final TreasuryNames names;
    private final OrganizationService organisations;
    private final SettingsAccess access;
    private final CurrentUser currentUser;
    private final AuditLog audit;
    private final Clock clock;

    public PayrollService(PayslipRepository payslips, PayslipLineRepository lines, DriverRepository drivers,
                          CollectionEntryRepository collections, PayrollContributionRepository contributions,
                          ItsBandRepository itsBands, ItsSettingsService its, RecoveryPolicyService policy,
                          OperationsSettingsService operations, DriverLedgerService driverLedger, Ledger ledger,
                          TreasuryNames names, OrganizationService organisations, SettingsAccess access,
                          CurrentUser currentUser, AuditLog audit, Clock clock) {
        this.payslips = payslips;
        this.lines = lines;
        this.drivers = drivers;
        this.collections = collections;
        this.contributions = contributions;
        this.itsBands = itsBands;
        this.its = its;
        this.policy = policy;
        this.operations = operations;
        this.driverLedger = driverLedger;
        this.ledger = ledger;
        this.names = names;
        this.organisations = organisations;
        this.access = access;
        this.currentUser = currentUser;
        this.audit = audit;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ reading

    /** Payslips of a month and their totals. */
    public PayrollView month(String periodText) {
        requireRead();
        OrganizationEntity org = organisations.current();
        YearMonth period = month("period", periodText);
        YearMonth first = operations.current().firstPayrollMonth();
        YearMonth current = YearMonth.from(organisations.today(org));
        List<PayslipEntity> found = payslips.findByOrganisationIdAndPeriodOrderByIdAsc(org.getId(), period.atDay(1));
        List<PayslipView> rows = views(org, found);
        rows = rows.stream().sorted((a, b) -> String.CASE_INSENSITIVE_ORDER.compare(a.driverName(), b.driverName()))
                .toList();
        boolean preparable = first != null && !period.isBefore(first) && !period.isAfter(current);
        return new PayrollView(period.toString(), first == null ? null : first.toString(), preparable, rows,
                totals(rows), org.getCurrency());
    }

    public PayslipView get(long id) {
        requireRead();
        OrganizationEntity org = organisations.current();
        return views(org, List.of(find(org, id))).get(0);
    }

    static PayrollView.Totals totals(List<PayslipView> rows) {
        int drafts = 0;
        int validated = 0;
        int paid = 0;
        int cancelled = 0;
        long gross = 0;
        long employee = 0;
        long itsTotal = 0;
        long recoveries = 0;
        long net = 0;
        long employer = 0;
        long cost = 0;
        long paidAmount = 0;
        long toPay = 0;
        for (PayslipView p : rows) {
            switch (p.status()) {
                case DRAFT -> drafts++;
                case VALIDATED -> {
                    validated++;
                    toPay += p.netPayable();
                }
                case PAID -> {
                    paid++;
                    paidAmount += p.netPayable();
                }
                case CANCELLED -> cancelled++;
            }
            if (p.status() == PayslipStatus.CANCELLED) {
                continue;
            }
            gross += p.gross();
            employee += p.employeeContributions();
            itsTotal += p.its();
            recoveries += p.advanceRecovered() + p.shortageRecovered() + p.otherDebtRecovered();
            net += p.netPayable();
            employer += p.employerCharges();
            cost += p.employerCost();
        }
        return new PayrollView.Totals(drafts, validated, paid, cancelled, gross, employee, itsTotal, recoveries, net,
                employer, cost, paidAmount, toPay);
    }

    // ------------------------------------------------------------------ drafts

    /** Creates the missing drafts of the month; returns the month. */
    @Transactional
    public PayrollView prepare(String periodText) {
        access.requireEdit(ModuleArea.PAYROLL);
        OrganizationEntity org = organisations.current();
        YearMonth period = month("period", periodText);
        checkMonth(org, period);
        CurrencyUnit currency = org.currencyUnit();
        Set<Long> ids = new LinkedHashSet<>();
        Map<Long, DriverEntity> byId = new LinkedHashMap<>();
        for (DriverEntity d : drivers.findByOrganisationIdOrderByLastNameAscFirstNameAsc(org.getId())) {
            byId.put(d.getId(), d);
            if (d.getStatus() == Driver.DriverStatus.ACTIVE) {
                ids.add(d.getId());
            }
        }
        ids.addAll(collections.driversBetween(org.getId(), period.atDay(1), period.atEndOfMonth()));
        Money zero = Money.zero(currency);
        for (Long id : ids) {
            if (active(org, period, id) != null || !byId.containsKey(id)) {
                continue;
            }
            Driver d = byId.get(id).toDomain(currency);
            PayrollResult r = PayrollCalculator.calculate(input(org, period, d, zero, null));
            Payslip draft = Payslip.draft(null, 0, period, id, d.payScheme(), base(org, period, id), zero, null, null, r);
            PayslipEntity saved = payslips.saveAndFlush(new PayslipEntity(org.getId(), draft, clock.instant()));
            writeLines(org, saved.getId(), r.lines());
            audit.created(AUDIT_TYPE, saved.getId(), snapshot(saved));
        }
        return month(period.toString());
    }

    /** Recomputes the drafts of the month with today's data (collections, settings, driver accounts). */
    @Transactional
    public PayrollView recomputeMonth(String periodText) {
        access.requireEdit(ModuleArea.PAYROLL);
        OrganizationEntity org = organisations.current();
        YearMonth period = month("period", periodText);
        for (PayslipEntity p : payslips.findByOrganisationIdAndPeriodOrderByIdAsc(org.getId(), period.atDay(1))) {
            if (p.getStatus() == PayslipStatus.DRAFT) {
                recompute(org, p);
            }
        }
        return month(period.toString());
    }

    @Transactional
    public PayslipView recompute(long id) {
        access.requireEdit(ModuleArea.PAYROLL);
        OrganizationEntity org = organisations.current();
        PayslipEntity p = draftOrFail(org, id);
        recompute(org, p);
        return views(org, List.of(p)).get(0);
    }

    /** Saves a draft changed by the user: adjustment of the gross and requested recoveries. */
    @Transactional
    public PayslipView save(long id, PayslipRequest r) {
        access.requireEdit(ModuleArea.PAYROLL);
        OrganizationEntity org = organisations.current();
        CurrencyUnit currency = org.currencyUnit();
        PayslipEntity entity = draftOrFail(org, id);
        if (r.version() != null && r.version() != entity.getVersion()) {
            throw new StaleDataException(AUDIT_TYPE, id, r.version());
        }
        Payslip p = entity.toDomain(currency, List.of());
        Driver d = driver(org, p.driverId());
        Money zero = Money.zero(currency);
        Money adjustment = r.adjustment() == null ? zero : Money.of(r.adjustment(), currency);
        String reason = TextRules.normalize(r.adjustmentReason());
        String note = TextRules.normalize(r.recoveryNote());
        List<FieldError> errors = new ArrayList<>();
        if (!adjustment.isZero() && reason == null) {
            errors.add(FieldError.of("adjustmentReason", "payroll.adjustmentReasonRequired"));
        }
        TextRules.maxLength(errors, "adjustmentReason", reason, 300);
        TextRules.maxLength(errors, "recoveryNote", note, 300);
        PayrollResult probe = PayrollCalculator.calculate(input(org, p.period(), d, adjustment, null));
        Recoveries max = probe.maxRecoveries();
        Recoveries wanted = new Recoveries(or(r.advanceRecovered(), max.advance(), currency),
                or(r.shortageRecovered(), max.shortage(), currency), or(r.otherDebtRecovered(), max.otherDebt(), currency));
        errors.addAll(PayrollCalculator.validateRequested(wanted, max));
        boolean lowered = errors.isEmpty() && !wanted.equals(max);
        if (lowered && note == null) {
            errors.add(FieldError.of("recoveryNote", "payroll.recoveryNoteRequired"));
        }
        ValidationException.throwIfAny(errors);
        PayrollResult result = lowered ? PayrollCalculator.calculate(input(org, p.period(), d, adjustment, wanted)) : probe;
        store(org, entity, d, adjustment, reason, lowered ? note : null, result);
        return views(org, List.of(entity)).get(0);
    }

    // ------------------------------------------------------------------ validation, payment, cancellation

    /**
     * Validates a draft (owner). A control recomputation runs first; when it changes an amount the updated draft is
     * kept (no rollback for the refusal) and the validation is refused so that it is reviewed.
     */
    @Transactional(noRollbackFor = ValidationException.class)
    public PayslipView validate(long id) {
        access.requireEdit(ModuleArea.PAYROLL_CONTROL);
        OrganizationEntity org = organisations.current();
        PayslipEntity entity = draftOrFail(org, id);
        Payslip before = entity.toDomain(org.currencyUnit(), List.of());
        recompute(org, entity);
        Payslip fresh = entity.toDomain(org.currencyUnit(), List.of());
        if (!sameAmounts(before, fresh)) {
            throw ValidationException.of(FieldError.of(null, "payroll.changedReview"));
        }
        if (fresh.netPayable().isNegative()) {
            throw ValidationException.of(FieldError.of(null, "payroll.warning.negativeNet"));
        }
        Payslip validated = fresh.validated(currentUser.name(), clock.instant());
        entity.apply(validated, clock.instant());
        payslips.saveAndFlush(entity);
        LocalDate today = organisations.today(org);
        String label = "Retenue sur salaire " + fresh.period();
        driverLedger.post(org, fresh.driverId(), today, LedgerRubric.ADVANCE, -fresh.advanceRecovered().minor(),
                LedgerSource.PAYROLL, id, label);
        driverLedger.post(org, fresh.driverId(), today, LedgerRubric.SHORTAGE, -fresh.shortageRecovered().minor(),
                LedgerSource.PAYROLL, id, label);
        driverLedger.post(org, fresh.driverId(), today, LedgerRubric.OTHER_DEBT, -fresh.otherDebtRecovered().minor(),
                LedgerSource.PAYROLL, id, label);
        audit.updated(AUDIT_TYPE, id, Map.of("status", PayslipStatus.DRAFT.name()),
                Map.of("status", PayslipStatus.VALIDATED.name(), "netPayable", fresh.netPayable().minor()), null);
        return views(org, List.of(entity)).get(0);
    }

    /** Records the payment made outside the application: an outflow linked to the payslip (owner). */
    @Transactional
    public PayslipView pay(long id, SalaryPaymentRequest r) {
        access.requireEdit(ModuleArea.PAYROLL_CONTROL);
        OrganizationEntity org = organisations.current();
        PayslipEntity entity = find(org, id);
        if (entity.getStatus() != PayslipStatus.VALIDATED) {
            throw ValidationException.of(FieldError.of(null, "payroll.payValidatedOnly"));
        }
        Payslip p = entity.toDomain(org.currencyUnit(), List.of());
        String reference = TextRules.normalizeSpaces(r.reference());
        Payslip paid;
        if (p.netPayable().isZero()) {
            paid = p.paid(r.date() == null ? organisations.today(org) : r.date(), null, reference, null);
        } else {
            List<FieldError> errors = new ArrayList<>();
            TextRules.required(errors, "accountId", r.accountId());
            TextRules.required(errors, "date", r.date());
            ValidationException.throwIfAny(errors);
            Driver d = driver(org, p.driverId());
            FinancialTransactionEntity posted = ledger.post(org, new FinancialTransaction(null, 0, r.date(), null,
                    TransactionDirection.OUTFLOW, ledger.system(org, SystemCategory.NET_SALARY).getId(), null,
                    r.accountId(), p.netPayable(), null, d.id(), "Salaire " + p.period() + " — " + d.displayName(),
                    reference, TransactionSource.PAYROLL, id, null, null, null));
            paid = p.paid(r.date(), r.accountId(), reference, posted.getId());
        }
        entity.apply(paid, clock.instant());
        payslips.saveAndFlush(entity);
        audit.updated(AUDIT_TYPE, id, Map.of("status", PayslipStatus.VALIDATED.name()),
                Map.of("status", PayslipStatus.PAID.name(), "amount", p.netPayable().minor()), reference);
        return views(org, List.of(entity)).get(0);
    }

    /**
     * Reverses the payment of a payslip (owner): its outflow is reversed today and the payslip is validated again.
     * Also reached from the Transactions screen through {@link PayrollReversals}.
     */
    @Transactional
    public FinancialTransactionEntity reversePayment(OrganizationEntity org, long id, String reason) {
        access.requireEdit(ModuleArea.PAYROLL_CONTROL);
        PayslipEntity entity = find(org, id);
        if (entity.getStatus() != PayslipStatus.PAID) {
            throw ValidationException.of(FieldError.of(null, "payroll.notPaid"));
        }
        Payslip p = entity.toDomain(org.currencyUnit(), List.of());
        FinancialTransactionEntity reversal = p.transactionId() == null ? null
                : ledger.reverse(org, p.transactionId(), reason, organisations.today(org));
        entity.apply(p.unpaid(), clock.instant());
        payslips.saveAndFlush(entity);
        audit.updated(AUDIT_TYPE, id, Map.of("status", PayslipStatus.PAID.name()),
                Map.of("status", PayslipStatus.VALIDATED.name()), reason);
        return reversal;
    }

    @Transactional
    public PayslipView reversePayment(long id, String reasonInput) {
        OrganizationEntity org = organisations.current();
        reversePayment(org, id, reason(reasonInput, "transaction.reversal.reasonRequired"));
        return views(org, List.of(find(org, id))).get(0);
    }

    /** Cancels a draft or a validated payslip not paid (owner); validated recoveries go back to the driver account. */
    @Transactional
    public PayslipView cancel(long id, String reasonInput) {
        access.requireEdit(ModuleArea.PAYROLL_CONTROL);
        OrganizationEntity org = organisations.current();
        String text = reason(reasonInput, "payroll.cancelReasonRequired");
        PayslipEntity entity = find(org, id);
        if (entity.getStatus() == PayslipStatus.PAID) {
            throw ValidationException.of(FieldError.of(null, "payroll.cancelPaid"));
        }
        if (entity.getStatus() == PayslipStatus.CANCELLED) {
            throw ValidationException.of(FieldError.of(null, "payroll.alreadyCancelled"));
        }
        Payslip p = entity.toDomain(org.currencyUnit(), List.of());
        if (p.status() == PayslipStatus.VALIDATED) {
            driverLedger.reverseBySource(org, LedgerSource.PAYROLL, id, organisations.today(org),
                    "Annulation du bulletin " + p.period());
        }
        entity.apply(p.cancelled(text), clock.instant());
        payslips.saveAndFlush(entity);
        audit.updated(AUDIT_TYPE, id, Map.of("status", p.status().name()),
                Map.of("status", PayslipStatus.CANCELLED.name()), text);
        return views(org, List.of(entity)).get(0);
    }

    // ------------------------------------------------------------------ calculation

    private PayrollInput input(OrganizationEntity org, YearMonth period, Driver d, Money adjustment,
                               Recoveries requested) {
        CurrencyUnit currency = org.currencyUnit();
        return new PayrollInput(period, d, base(org, period, d.id()), adjustment,
                contributions.findByOrganisationIdOrderByCodeAscEffectiveFromDesc(org.getId()).stream()
                        .map(c -> c.toDomain(currency)).toList(),
                its.current(),
                itsBands.findByOrganisationId(org.getId()).stream().map(b -> b.toDomain(currency)).toList(),
                driverLedger.balance(org, d.id()), policy.current(), requested);
    }

    private Money base(OrganizationEntity org, YearMonth period, long driverId) {
        return Money.of(collections.receivedBetween(org.getId(), driverId, period.atDay(1), period.atEndOfMonth()),
                org.currencyUnit());
    }

    /** Recomputes a draft: the recoveries chosen by the user are kept, lowered to the new proposal if needed. */
    private void recompute(OrganizationEntity org, PayslipEntity entity) {
        Payslip p = entity.toDomain(org.currencyUnit(), List.of());
        Driver d = driver(org, p.driverId());
        Recoveries wanted = requested(p);
        PayrollResult probe = PayrollCalculator.calculate(input(org, p.period(), d, p.adjustment(), null));
        Recoveries clamped = wanted == null ? null : clamp(wanted, probe.maxRecoveries());
        PayrollResult r = clamped == null ? probe
                : PayrollCalculator.calculate(input(org, p.period(), d, p.adjustment(), clamped));
        store(org, entity, d, p.adjustment(), p.adjustmentReason(), p.recoveryNote(), r);
    }

    private void store(OrganizationEntity org, PayslipEntity entity, Driver d, Money adjustment, String reason,
                       String note, PayrollResult r) {
        Payslip before = entity.toDomain(org.currencyUnit(), List.of());
        Payslip updated = Payslip.draft(entity.getId(), entity.getVersion(), before.period(), before.driverId(),
                d.payScheme(), base(org, before.period(), d.id()), adjustment, reason, note, r);
        entity.apply(updated, clock.instant());
        payslips.saveAndFlush(entity);
        lines.deleteByPayslipId(entity.getId());
        lines.flush();
        writeLines(org, entity.getId(), r.lines());
        if (!sameAmounts(before, updated)) {
            audit.updated(AUDIT_TYPE, entity.getId(), amounts(before), amounts(updated), null);
        }
    }

    private void writeLines(OrganizationEntity org, long payslipId, List<PayslipLine> computed) {
        int position = 1;
        List<PayslipLineEntity> rows = new ArrayList<>();
        for (PayslipLine l : computed) {
            rows.add(new PayslipLineEntity(org.getId(), payslipId, position++, l));
        }
        lines.saveAllAndFlush(rows);
    }

    /** Recoveries chosen by the user (note filled in); null = the proposed recoveries. */
    private static Recoveries requested(Payslip p) {
        return p.recoveryNote() == null ? null : p.recoveries();
    }

    private static Recoveries clamp(Recoveries wanted, Recoveries max) {
        return new Recoveries(min(wanted.advance(), max.advance()), min(wanted.shortage(), max.shortage()),
                min(wanted.otherDebt(), max.otherDebt()));
    }

    private static Money min(Money a, Money b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    private static Money or(Long minor, Money fallback, CurrencyUnit currency) {
        return minor == null ? fallback : Money.of(minor, currency);
    }

    static boolean sameAmounts(Payslip a, Payslip b) {
        return Objects.equals(amounts(a), amounts(b));
    }

    static Map<String, Object> amounts(Payslip p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("base", p.collectionsBase().minor());
        m.put("gross", p.gross().minor());
        m.put("employee", p.employeeContributions().minor());
        m.put("its", p.its().minor());
        m.put("advance", p.advanceRecovered().minor());
        m.put("shortage", p.shortageRecovered().minor());
        m.put("otherDebt", p.otherDebtRecovered().minor());
        m.put("net", p.netPayable().minor());
        m.put("employer", p.employerCharges().minor());
        return m;
    }

    // ------------------------------------------------------------------ helpers

    private void requireRead() {
        if (!access.roleCanEdit(ModuleArea.PAYROLL)) {
            throw new AccessDeniedException("Payslips are read by the owner and the accountant");
        }
    }

    private void checkMonth(OrganizationEntity org, YearMonth period) {
        if (period.atDay(1).isAfter(organisations.today(org))) {
            throw ValidationException.of(FieldError.of("period", "payroll.periodFuture"));
        }
        YearMonth first = operations.current().firstPayrollMonth();
        if (first == null) {
            throw ValidationException.of(FieldError.of("period", "payroll.noStartDate"));
        }
        if (period.isBefore(first)) {
            throw ValidationException.of(FieldError.of("period", "payroll.beforeFirstMonth", label(period),
                    label(first)));
        }
    }

    static String label(YearMonth month) {
        return month.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.FRENCH));
    }

    static YearMonth month(String field, String text) {
        if (text == null || text.isBlank()) {
            throw ValidationException.of(FieldError.of(field, "validation.required"));
        }
        try {
            return YearMonth.parse(text.trim());
        } catch (DateTimeParseException e) {
            throw ValidationException.of(FieldError.of(field, "validation.month"));
        }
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

    private PayslipEntity active(OrganizationEntity org, YearMonth period, long driverId) {
        return payslips.findFirstByOrganisationIdAndPeriodAndDriverIdAndStatusNot(org.getId(), period.atDay(1),
                driverId, PayslipStatus.CANCELLED).orElse(null);
    }

    private PayslipEntity find(OrganizationEntity org, long id) {
        return payslips.findByIdAndOrganisationId(id, org.getId())
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "payroll.unknown")));
    }

    private PayslipEntity draftOrFail(OrganizationEntity org, long id) {
        PayslipEntity p = find(org, id);
        if (p.getStatus() != PayslipStatus.DRAFT) {
            throw ValidationException.of(FieldError.of(null, "payroll.notDraft"));
        }
        return p;
    }

    private Driver driver(OrganizationEntity org, long id) {
        return drivers.findByIdAndOrganisationId(id, org.getId())
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "payroll.driverUnknown")))
                .toDomain(org.currencyUnit());
    }

    private Map<String, Object> snapshot(PayslipEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("period", e.getPeriod().toString());
        m.put("driverId", e.getDriverId());
        m.put("status", e.getStatus().name());
        m.put("gross", e.getGross());
        m.put("netPayable", e.getNetPayable());
        return m;
    }

    // ------------------------------------------------------------------ views

    private List<PayslipView> views(OrganizationEntity org, List<PayslipEntity> entities) {
        if (entities.isEmpty()) {
            return List.of();
        }
        CurrencyUnit currency = org.currencyUnit();
        TreasuryNames.Names n = names.load(org.getId());
        Map<Long, List<PayslipLine>> linesById = lines.findByPayslipIdInOrderByPayslipIdAscPositionAsc(
                        entities.stream().map(PayslipEntity::getId).toList()).stream()
                .collect(Collectors.groupingBy(PayslipLineEntity::getPayslipId, LinkedHashMap::new,
                        Collectors.mapping(l -> l.toDomain(currency), Collectors.toList())));
        Map<Long, DriverBalance> balances = driverLedger.balances(org);
        Map<Long, Driver> driverById = new LinkedHashMap<>();
        List<PayslipView> views = new ArrayList<>();
        for (PayslipEntity e : entities) {
            Payslip p = e.toDomain(currency, linesById.getOrDefault(e.getId(), List.of()));
            Driver d = driverById.computeIfAbsent(p.driverId(), k -> driver(org, k));
            Recoveries max = null;
            List<String> warnings = List.of();
            if (p.status() == PayslipStatus.DRAFT) {
                PayrollResult probe = PayrollCalculator.calculate(input(org, p.period(), d, p.adjustment(), null));
                max = probe.maxRecoveries();
                warnings = probe.warnings();
            }
            DriverBalance b = balances.get(p.driverId());
            PayslipView.DebtsView debts = b == null ? new PayslipView.DebtsView(0, 0, 0)
                    : new PayslipView.DebtsView(b.shortageDue().minor(), b.advanceDue().minor(),
                    b.otherDebtDue().minor());
            views.add(new PayslipView(p.id(), e.getVersion(), p.period().toString(), p.driverId(), d.displayName(),
                    p.payScheme(), Inputs.basisPoints(d.commissionRate()), Inputs.minor(d.fixedSalary()),
                    p.collectionsBase().minor(), p.fixedPart().minor(), p.commission().minor(),
                    p.adjustment().minor(), p.adjustmentReason(), p.gross().minor(), p.employeeContributions().minor(),
                    p.its().minor(), p.itsParts(), p.netBeforeRecoveries().minor(), p.advanceRecovered().minor(),
                    p.shortageRecovered().minor(), p.otherDebtRecovered().minor(), p.recoveryNote(),
                    p.netPayable().minor(), p.employerCharges().minor(), p.employerCost().minor(), p.status(),
                    p.validatedBy(), p.validatedAt(), p.paidDate(), p.accountId(),
                    p.accountId() == null ? null : n.account(p.accountId()), p.paymentReference(), p.transactionId(),
                    p.cancelReason(), p.lines().stream().map(l -> new PayslipLineView(l.code(), l.name(), l.group(),
                    l.payer(), l.base().minor(), l.rate().basisPoints(), l.amount().minor())).toList(),
                    max == null ? null : max.advance().minor(), max == null ? null : max.shortage().minor(),
                    max == null ? null : max.otherDebt().minor(), debts, warnings, org.getCurrency()));
        }
        return views;
    }
}
