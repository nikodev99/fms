package org.gu.fms.server.fund;

import org.gu.fms.domain.allocation.AllocationBasis;
import org.gu.fms.domain.allocation.AllocationPurpose;
import org.gu.fms.domain.allocation.AllocationRule;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.driver.Driver;
import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.domain.finance.TransactionNature;
import org.gu.fms.domain.finance.TransactionSource;
import org.gu.fms.domain.fund.FundAllocator;
import org.gu.fms.domain.fund.FundEntryKind;
import org.gu.fms.domain.fund.FundKind;
import org.gu.fms.domain.loan.LoanStatus;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.domain.vehicle.VehicleStatus;
import org.gu.fms.server.allocation.AllocationRuleEntity;
import org.gu.fms.server.allocation.AllocationRuleRepository;
import org.gu.fms.server.driver.DriverEntity;
import org.gu.fms.server.driver.DriverRepository;
import org.gu.fms.server.employee.EmployeeService;
import org.gu.fms.server.finance.*;
import org.gu.fms.server.fund.api.FundViews;
import org.gu.fms.server.loan.LoanEntity;
import org.gu.fms.server.loan.LoanInstalmentEntity;
import org.gu.fms.server.loan.LoanInstalmentRepository;
import org.gu.fms.server.loan.LoanRepository;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.crud.DisplayFormats;
import org.gu.fms.server.report.ReportService;
import org.gu.fms.server.settings.*;
import org.gu.fms.server.subscription.FmsFeatures;
import org.gu.fms.server.vehicle.VehicleEntity;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

/**
 * Funds ("GL", ADR SaaS-009, Standard): envelopes earmarked on the real cash. The money stays in Cash, Mobile Money and
 * the banks; every franc of the consolidated cash belongs to a fund, and what no fund holds is the owner's (what he
 * can withdraw).
 * <ul>
 *   <li>One fund per provision rule (the owner's income excepted: it is the owner's fund), one for the salaries, one
 *       per loan (with {@code advanced_loans}).</li>
 *   <li>Filled at the validation of the daily points ({@link FundAllocator}), and by the km provisions when a higher
 *       mileage is recorded.</li>
 *   <li>Used by the outflows: the fund chosen by the user ({@link FundChoice}), otherwise the salaries for a salary or
 *       an advance, the loan's for an instalment, the category's fund, else the owner's. A reversal gives the money
 *       back to the fund that paid. An outflow is never refused for lack of money in its fund: the fund goes negative
 *       and an alert shows it (decision of 10/12/2026).</li>
 *   <li>The owner moves money between funds (and from or to his own).</li>
 * </ul>
 * Without the feature (Basic, or after a downgrade) nothing is shared out nor followed; the history stays readable.
 */
@Service
@Transactional(readOnly = true)
public class FundService implements LedgerListener {

    static final String AUDIT_TYPE = "fund";

    private final FundRepository funds;
    private final FundEntryRepository entries;
    private final FundAllocationRepository allocations;
    private final AllocationRuleRepository rules;
    private final LoanRepository loans;
    private final LoanInstalmentRepository instalments;
    private final TransactionCategoryRepository categories;
    private final FinancialAccountRepository accounts;
    private final DriverRepository drivers;
    private final EmployeeService employees;
    private final VehicleRepository vehicles;
    private final Ledger ledger;
    private final OrganizationService organisations;
    private final SettingsAccess access;
    private final AuditLog audit;
    private final Clock clock;

    public FundService(FundRepository funds, FundEntryRepository entries, FundAllocationRepository allocations,
                       AllocationRuleRepository rules, LoanRepository loans, LoanInstalmentRepository instalments,
                       TransactionCategoryRepository categories, FinancialAccountRepository accounts,
                       DriverRepository drivers, EmployeeService employees, VehicleRepository vehicles, Ledger ledger,
                       OrganizationService organisations, SettingsAccess access, AuditLog audit, Clock clock) {
        this.funds = funds;
        this.entries = entries;
        this.allocations = allocations;
        this.rules = rules;
        this.loans = loans;
        this.instalments = instalments;
        this.categories = categories;
        this.accounts = accounts;
        this.drivers = drivers;
        this.employees = employees;
        this.vehicles = vehicles;
        this.ledger = ledger;
        this.organisations = organisations;
        this.access = access;
        this.audit = audit;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ entitlement

    public boolean enabled() {
        return access.hasFeature(FmsFeatures.FUND_ACCOUNTING);
    }

    private boolean loansEnabled() {
        return enabled() && access.hasFeature(FmsFeatures.ADVANCED_LOANS);
    }

    // ------------------------------------------------------------------ reading

    /** Funds with their balance and the movements of the month; the owner's fund and the consolidated cash. */
    @Transactional
    public FundViews.FundsView overview(String monthText) {
        requireRead();
        OrganizationEntity org = organisations.current();
        LocalDate today = organisations.today(org);
        YearMonth month = monthText == null || monthText.isBlank() ? YearMonth.from(today)
                : ReportService.month("month", monthText);
        boolean enabled = enabled();
        if (enabled) {
            sync(org);
        }
        Map<Long, Long> balances = balances(org);
        Map<Long, long[]> moves = new HashMap<>();
        for (Object[] row : entries.movements(org.getId(), month.atDay(1), month.atEndOfMonth())) {
            long fund = n(row[0]);
            long[] m = moves.computeIfAbsent(fund, k -> new long[3]);
            FundEntryKind kind = FundEntryKind.valueOf((String) row[1]);
            long amount = n(row[2]);
            switch (kind) {
                case ALLOCATION -> m[0] += amount;
                case SPENDING, REVERSAL -> m[1] -= amount;
                case TRANSFER -> m[2] += amount;
            }
        }
        Map<Long, List<Long>> mapped = new HashMap<>();
        List<FundViews.CategoryLink> outflowCategories = new ArrayList<>();
        for (TransactionCategoryEntity c : categories.findByOrganisationIdOrderByDirectionAscSystemDescNameAsc(org.getId())) {
            if (c.getFundId() != null) {
                mapped.computeIfAbsent(c.getFundId(), k -> new ArrayList<>()).add(c.getId());
            }
            if (c.getDirection() == TransactionDirection.OUTFLOW && c.getNature() != TransactionNature.TRANSFER) {
                outflowCategories.add(new FundViews.CategoryLink(c.getId(), c.getName(), c.getFundId()));
            }
        }
        Map<Long, AllocationRule> ruleById = new HashMap<>();
        for (AllocationRuleEntity r : rules.findByOrganisationIdOrderByNameAsc(org.getId())) {
            ruleById.put(r.getId(), r.toDomain(org.currencyUnit()));
        }
        List<FundViews.FundView> rows = new ArrayList<>();
        long reserved = 0;
        for (FundEntity f : funds.findByOrganisationIdOrderByIdAsc(org.getId())) {
            long balance = balances.getOrDefault(f.getId(), 0L);
            reserved += balance;
            long[] m = moves.getOrDefault(f.getId(), new long[3]);
            AllocationRule rule = f.getAllocationRuleId() == null ? null : ruleById.get(f.getAllocationRuleId());
            rows.add(new FundViews.FundView(f.getId(), f.getKind(), f.getName(), f.isActive(),
                    f.getAllocationRuleId(), rule == null ? null : rule.basis(), rule == null ? null : rule.purpose(),
                    f.getLoanId(), balance, m[0], m[1], m[2], balance < 0,
                    mapped.getOrDefault(f.getId(), List.of())));
        }
        rows.sort(Comparator.comparingInt(a -> order(a.kind())));
        long consolidated = consolidated(org);
        return new FundViews.FundsView(enabled, loansEnabled(), month.toString(), consolidated, reserved,
                consolidated - reserved, rows, outflowCategories, org.getCurrency());
    }

    /** Movements of a fund over [from, to], newest first. */
    public List<FundViews.EntryView> entries(long fundId, LocalDate from, LocalDate to) {
        requireRead();
        OrganizationEntity org = organisations.current();
        FundEntity fund = fund(org, fundId);
        Map<Long, String> names = new HashMap<>();
        funds.findByOrganisationIdOrderByIdAsc(org.getId()).forEach(f -> names.put(f.getId(), f.getName()));
        return entries.findByOrganisationIdAndFundIdAndDateBetweenOrderByDateDescIdDesc(org.getId(), fund.getId(), from,
                        to).stream()
                .map(e -> new FundViews.EntryView(e.getId(), e.getDate(), e.getKind(), e.getAmount(), e.getBasis(),
                        e.getLabel(), e.getTransactionId(), e.getKind() == FundEntryKind.TRANSFER
                        ? (e.getPeerFundId() == null ? null : names.get(e.getPeerFundId())) : null,
                        e.getKind() == FundEntryKind.TRANSFER && e.getPeerFundId() == null, e.getCreatedBy(),
                        e.getCreatedAt()))
                .toList();
    }

    /** Balance of every fund (all funds, active or not). */
    public Map<Long, Long> balances(OrganizationEntity org) {
        Map<Long, Long> result = new HashMap<>();
        for (Object[] row : entries.balances(org.getId())) {
            result.put(n(row[0]), n(row[1]));
        }
        return result;
    }

    /** A fund below zero, its shortfall formatted (alerts). */
    public record Shortfall(long fundId, String name, String shortfall) {
    }

    /** Funds below zero, for the members who read the funds. Empty without the feature. */
    public List<Shortfall> negative() {
        if (!enabled() || !access.roleCanEdit(ModuleArea.FUNDS)) {
            return List.of();
        }
        OrganizationEntity org = organisations.current();
        Map<Long, Long> balances = balances(org);
        List<Shortfall> result = new ArrayList<>();
        for (FundEntity f : funds.findByOrganisationIdOrderByIdAsc(org.getId())) {
            long b = balances.getOrDefault(f.getId(), 0L);
            if (b < 0) {
                result.add(new Shortfall(f.getId(), f.getName(), DisplayFormats.money(-b, org.currencyUnit())));
            }
        }
        return result;
    }

    /** Balance of the fund of a loan, null without one. */
    public Long loanFundBalance(OrganizationEntity org, long loanId) {
        return funds.findByOrganisationIdAndLoanId(org.getId(), loanId)
                .map(f -> balances(org).getOrDefault(f.getId(), 0L)).orElse(null);
    }

    /** Consolidated cash: active accounts included in it. */
    long consolidated(OrganizationEntity org) {
        Map<Long, Long> balances = ledger.balances(org);
        long total = 0;
        for (FinancialAccountEntity a : accounts.findByOrganisationIdOrderByIdAsc(org.getId())) {
            if (a.isActive() && a.isIncludedInConsolidated()) {
                total += balances.getOrDefault(a.getId(), a.getOpeningBalance());
            }
        }
        return total;
    }

    // ------------------------------------------------------------------ owner's decisions

    /**
     * Moves money between two funds, or from / to the owner's ({@code null}). Never more than the source holds: a
     * fund is not emptied below zero by a transfer, and the owner cannot reserve money the cash does not have.
     */
    @Transactional
    public FundViews.FundsView transfer(FundViews.TransferRequest r) {
        access.requireEdit(ModuleArea.TREASURY_CONTROL);
        access.requireFeature(FmsFeatures.FUND_ACCOUNTING);
        OrganizationEntity org = organisations.current();
        sync(org);
        List<FieldError> errors = new ArrayList<>();
        if (r.amount() == null || r.amount() <= 0) {
            errors.add(FieldError.of("amount", "validation.positive"));
        }
        if (r.fromFundId() == null && r.toFundId() == null || r.fromFundId() != null && r.fromFundId().equals(r.toFundId())) {
            errors.add(FieldError.of("toFundId", "fund.transfer.same"));
        }
        String label = TextRules.normalizeSpaces(r.label());
        TextRules.maxLength(errors, "label", label, 200);
        ValidationException.throwIfAny(errors);
        FundEntity from = r.fromFundId() == null ? null : fund(org, r.fromFundId());
        FundEntity to = r.toFundId() == null ? null : fund(org, r.toFundId());
        if (to != null && !to.isActive()) {
            throw ValidationException.of(FieldError.of("toFundId", "fund.inactive", to.getName()));
        }
        Map<Long, Long> balances = balances(org);
        long available = from == null ? consolidated(org) - balances.values().stream().mapToLong(Long::longValue).sum()
                : balances.getOrDefault(from.getId(), 0L);
        if (r.amount() > available) {
            throw ValidationException.of(FieldError.of("amount", "fund.transfer.insufficient",
                    from == null ? "owner" : from.getName(), Math.max(0, available)));
        }
        LocalDate day = organisations.today(org);
        String text = label != null ? label : "Transfert " + (from == null ? "du propriétaire" : from.getName())
                + " → " + (to == null ? "propriétaire" : to.getName());
        Instant now = clock.instant();
        if (from != null) {
            entries.saveAndFlush(new FundEntryEntity(org.getId(), from.getId(), day, FundEntryKind.TRANSFER, -r.amount(),
                    null, null, null, to == null ? null : to.getId(), null, text, ledger.user(), now));
        }
        if (to != null) {
            entries.saveAndFlush(new FundEntryEntity(org.getId(), to.getId(), day, FundEntryKind.TRANSFER, r.amount(),
                    null, null, null, from == null ? null : from.getId(), null, text, ledger.user(), now));
        }
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("from", from == null ? "owner" : from.getName());
        details.put("to", to == null ? "owner" : to.getName());
        details.put("amount", r.amount());
        audit.updated(AUDIT_TYPE, from != null ? from.getId() : to.getId(), Map.of(), details, text);
        return overview(null);
    }

    /** Categories of outflows paid by default by a fund of provision or of salaries. */
    @Transactional
    public FundViews.FundsView categories(long fundId, List<Long> categoryIds) {
        access.requireEdit(ModuleArea.TREASURY_CONTROL);
        access.requireFeature(FmsFeatures.FUND_ACCOUNTING);
        OrganizationEntity org = organisations.current();
        FundEntity fund = fund(org, fundId);
        if (fund.getKind() == FundKind.LOAN) {
            throw ValidationException.of(FieldError.of("categoryIds", "fund.categories.loan"));
        }
        Set<Long> wanted = new HashSet<>(categoryIds == null ? List.of() : categoryIds);
        List<String> before = new ArrayList<>();
        List<String> after = new ArrayList<>();
        for (TransactionCategoryEntity c : categories.findByOrganisationIdOrderByDirectionAscSystemDescNameAsc(org.getId())) {
            boolean mine = fund.getId().equals(c.getFundId());
            if (mine) {
                before.add(c.getName());
            }
            if (wanted.contains(c.getId())) {
                if (c.getDirection() != TransactionDirection.OUTFLOW || c.getNature() == TransactionNature.TRANSFER) {
                    throw ValidationException.of(FieldError.of("categoryIds", "fund.categories.outflowOnly", c.getName()));
                }
                after.add(c.getName());
                if (!mine) {
                    c.setFundId(fund.getId());
                    categories.saveAndFlush(c);
                }
            } else if (mine) {
                c.setFundId(null);
                categories.saveAndFlush(c);
            }
        }
        audit.updated(AUDIT_TYPE, fund.getId(), Map.of("categories", before), Map.of("categories", after), null);
        return overview(null);
    }

    // ------------------------------------------------------------------ share-out

    /** A validated batch of daily points: [driver id, received] of each driver validated. */
    public record Validated(long driverId, long received) {
    }

    /** Shares out the collections of a batch of daily points just validated (no effect without the feature). */
    @Transactional
    public void allocateDay(OrganizationEntity org, LocalDate day, List<Validated> batch) {
        if (!enabled()) {
            return;
        }
        sync(org);
        CurrencyUnit currency = org.currencyUnit();
        boolean first = !allocations.existsByOrganisationIdAndDateAndKindAndFirstOfDayTrue(org.getId(), day,
                FundAllocationEntity.DAY);
        Map<Long, DriverEntity> driverById = new HashMap<>();
        long monthlySalaries = employees.activeMonthlySalaries(org, day);
        for (DriverEntity d : drivers.findByOrganisationIdOrderByLastNameAscFirstNameAsc(org.getId())) {
            driverById.put(d.getId(), d);
            var domain = d.toDomain(currency);
            if (d.getStatus() == Driver.DriverStatus.ACTIVE && domain.payScheme() != null && domain.payScheme().hasFixedPart()
                    && domain.fixedSalary() != null && (domain.hireDate() == null || !domain.hireDate().isAfter(day))) {
                monthlySalaries += domain.fixedSalary().minor();
            }
        }
        List<FundAllocator.DriverCollection> collections = new ArrayList<>();
        for (Validated v : batch) {
            DriverEntity d = driverById.get(v.driverId());
            var domain = d == null ? null : d.toDomain(currency);
            boolean commission = domain != null && domain.payScheme() != null && domain.payScheme().hasCommission();
            collections.add(new FundAllocator.DriverCollection(v.driverId(), Money.of(v.received(), currency),
                    commission ? domain.commissionRate() : null));
        }
        FundEntity payroll = funds.findFirstByOrganisationIdAndKind(org.getId(), FundKind.PAYROLL).orElseThrow();
        List<FundAllocator.LoanTarget> loanTargets = new ArrayList<>();
        List<FundAllocator.ProvisionTarget> provisions = new ArrayList<>();
        Map<Long, AllocationRule> ruleById = ruleById(org);
        Map<Long, Long> monthInstalments = monthInstalments(org, YearMonth.from(day));
        for (FundEntity f : funds.findByOrganisationIdOrderByIdAsc(org.getId())) {
            if (!f.isActive()) {
                continue;
            }
            if (f.getKind() == FundKind.PROVISION && ruleById.containsKey(f.getAllocationRuleId())) {
                provisions.add(new FundAllocator.ProvisionTarget(f.getId(), ruleById.get(f.getAllocationRuleId())));
            } else if (f.getKind() == FundKind.LOAN && monthInstalments.containsKey(f.getLoanId())) {
                loanTargets.add(new FundAllocator.LoanTarget(f.getId(),
                        Money.of(monthInstalments.get(f.getLoanId()), currency)));
            }
        }
        int inService = (int) vehicles.findByOrganisationIdOrderByRegistrationAsc(org.getId()).stream()
                .filter(FundService::inService).count();
        FundAllocator.Result result = FundAllocator.allocate(new FundAllocator.Input(day, first, collections,
                payroll.getId(), Money.of(monthlySalaries, currency), loanTargets, provisions, inService, currency));
        Instant now = clock.instant();
        FundAllocationEntity allocation = allocations.saveAndFlush(new FundAllocationEntity(org.getId(), day,
                FundAllocationEntity.DAY, first, result.collections().minor(), null, null, ledger.user(), now));
        String label = "Point du " + day;
        for (FundAllocator.Share s : result.shares()) {
            if (s.amount().isPositive()) {
                entries.save(new FundEntryEntity(org.getId(), s.fundId(), day, FundEntryKind.ALLOCATION,
                        s.amount().minor(), allocation.getId(), null, null, null, s.basis(), label, ledger.user(), now));
            }
        }
        entries.flush();
    }

    /** A higher mileage was recorded on a vehicle: the km provisions take their share (no effect without them). */
    @Transactional
    public void allocateKm(OrganizationEntity org, long vehicleId, LocalDate day, long previousKm, long newKm,
                           String registration) {
        long km = newKm - previousKm;
        if (km <= 0 || previousKm <= 0 || !enabled()) {
            return;
        }
        sync(org);
        Map<Long, AllocationRule> ruleById = ruleById(org);
        List<FundAllocator.Share> shares = new ArrayList<>();
        for (FundEntity f : funds.findByOrganisationIdOrderByIdAsc(org.getId())) {
            AllocationRule r = f.getAllocationRuleId() == null ? null : ruleById.get(f.getAllocationRuleId());
            if (f.isActive() && r != null && r.basis() == AllocationBasis.PER_KM) {
                Money amount = FundAllocator.perKm(r, km, org.currencyUnit());
                if (amount.isPositive()) {
                    shares.add(new FundAllocator.Share(f.getId(), amount, "fund.basis.PER_KM"));
                }
            }
        }
        if (shares.isEmpty()) {
            return;
        }
        Instant now = clock.instant();
        FundAllocationEntity allocation = allocations.saveAndFlush(new FundAllocationEntity(org.getId(), day,
                FundAllocationEntity.KM, false, 0, vehicleId, km, ledger.user(), now));
        for (FundAllocator.Share s : shares) {
            entries.save(new FundEntryEntity(org.getId(), s.fundId(), day, FundEntryKind.ALLOCATION, s.amount().minor(),
                    allocation.getId(), null, null, null, s.basis(), km + " km — " + registration, ledger.user(), now));
        }
        entries.flush();
    }

    // ------------------------------------------------------------------ outflows (ledger listener)

    @Override
    public void posted(OrganizationEntity org, FinancialTransactionEntity t) {
        if (t.getDirection() != TransactionDirection.OUTFLOW || t.getReversalOfId() != null
                || t.getNature() == TransactionNature.TRANSFER || !enabled()) {
            return;
        }
        sync(org);
        Long choice = FundChoice.current();
        FundEntity fund;
        if (choice != null) {
            if (choice == FundChoice.OWNER) {
                return;
            }
            fund = fund(org, choice);
            checkChoice(org, fund, t);
        } else {
            fund = defaultFund(org, t);
        }
        if (fund == null) {
            return;
        }
        entries.saveAndFlush(new FundEntryEntity(org.getId(), fund.getId(), t.getDate(), FundEntryKind.SPENDING,
                -t.getAmount(), null, t.getId(), null, null, null, t.getLabel() == null ? "Sortie" : t.getLabel(),
                ledger.user(), clock.instant()));
    }

    @Override
    public void reversed(OrganizationEntity org, FinancialTransactionEntity original, FinancialTransactionEntity reversal) {
        entries.findFirstByOrganisationIdAndTransactionIdAndKind(org.getId(), original.getId(), FundEntryKind.SPENDING)
                .ifPresent(spent -> entries.saveAndFlush(new FundEntryEntity(org.getId(), spent.getFundId(),
                        reversal.getDate(), FundEntryKind.REVERSAL, -spent.getAmount(), null, reversal.getId(),
                        spent.getId(), null, null, "Contre-passation — " + spent.getLabel(), ledger.user(),
                        clock.instant())));
    }

    /**
     * A fund chosen by the user: active; a loan's only for an instalment of that loan (and an instalment only by its
     * loan's fund or the owner's).
     */
    private void checkChoice(OrganizationEntity org, FundEntity fund, FinancialTransactionEntity t) {
        if (!fund.isActive()) {
            throw ValidationException.of(FieldError.of("fundId", "fund.inactive", fund.getName()));
        }
        Long loanOfInstalment = t.getSource() == TransactionSource.LOAN ? loanOf(org, t.getSourceId()) : null;
        if (fund.getKind() == FundKind.LOAN && !fund.getLoanId().equals(loanOfInstalment)) {
            throw ValidationException.of(FieldError.of("fundId", "fund.loanOnlyForItsInstalments", fund.getName()));
        }
        if (loanOfInstalment != null && fund.getKind() != FundKind.LOAN) {
            throw ValidationException.of(FieldError.of("fundId", "fund.instalmentFromLoanOrOwner"));
        }
    }

    /** Salaries and advances: the salaries'; an instalment: its loan's; else the category's; null = the owner's. */
    private FundEntity defaultFund(OrganizationEntity org, FinancialTransactionEntity t) {
        TransactionSource source = t.getSource();
        if (source == TransactionSource.PAYROLL || source == TransactionSource.ADVANCE) {
            return funds.findFirstByOrganisationIdAndKind(org.getId(), FundKind.PAYROLL).orElse(null);
        }
        if (source == TransactionSource.LOAN) {
            Long loan = loanOf(org, t.getSourceId());
            return loan == null ? null : funds.findByOrganisationIdAndLoanId(org.getId(), loan)
                    .filter(FundEntity::isActive).orElse(null);
        }
        if (t.getCategoryId() == null) {
            return null;
        }
        return categories.findByIdAndOrganisationId(t.getCategoryId(), org.getId())
                .map(TransactionCategoryEntity::getFundId)
                .flatMap(id -> funds.findByIdAndOrganisationId(id, org.getId()))
                .filter(FundEntity::isActive)
                .orElse(null);
    }

    private Long loanOf(OrganizationEntity org, Long instalmentId) {
        return instalmentId == null ? null : instalments.findByIdAndOrganisationId(instalmentId, org.getId())
                .map(LoanInstalmentEntity::getLoanId).orElse(null);
    }

    /** The fund of a loan, created if needed; null without the features. */
    public Long loanFundId(OrganizationEntity org, long loanId) {
        if (!loansEnabled()) {
            return null;
        }
        sync(org);
        return funds.findByOrganisationIdAndLoanId(org.getId(), loanId).map(FundEntity::getId).orElse(null);
    }

    // ------------------------------------------------------------------ funds follow the rules and the loans

    /**
     * Creates the missing funds: the salaries, one per provision rule (not the owner's income), one per active loan
     * (with {@code advanced_loans}); names and states follow their rule or loan. Never deletes a fund.
     */
    @Transactional
    public void sync(OrganizationEntity org) {
        Instant now = clock.instant();
        List<FundEntity> existing = funds.findByOrganisationIdOrderByIdAsc(org.getId());
        Map<Long, FundEntity> byRule = new HashMap<>();
        Map<Long, FundEntity> byLoan = new HashMap<>();
        boolean payroll = false;
        for (FundEntity f : existing) {
            if (f.getKind() == FundKind.PAYROLL) {
                payroll = true;
            } else if (f.getAllocationRuleId() != null) {
                byRule.put(f.getAllocationRuleId(), f);
            } else if (f.getLoanId() != null) {
                byLoan.put(f.getLoanId(), f);
            }
        }
        if (!payroll) {
            funds.saveAndFlush(new FundEntity(org.getId(), FundKind.PAYROLL, "Salaires", null, null, true, now));
        }
        for (AllocationRuleEntity r : rules.findByOrganisationIdOrderByNameAsc(org.getId())) {
            AllocationRule rule = r.toDomain(org.currencyUnit());
            if (rule.purpose() == AllocationPurpose.OWNER_INCOME) {
                continue;
            }
            String name = cut(rule.name());
            FundEntity f = byRule.get(r.getId());
            if (f == null) {
                funds.saveAndFlush(new FundEntity(org.getId(), FundKind.PROVISION, name, r.getId(), null, rule.active(),
                        now));
            } else if (f.follow(name, rule.active(), now)) {
                funds.saveAndFlush(f);
            }
        }
        if (loansEnabled()) {
            for (LoanEntity l : loans.findByOrganisationIdOrderByIdDesc(org.getId())) {
                boolean active = l.getStatus() == LoanStatus.ACTIVE;
                FundEntity f = byLoan.get(l.getId());
                String name = cut("Emprunt — " + l.toDomain(org.currencyUnit(), List.of()).label());
                if (f == null && active) {
                    funds.saveAndFlush(new FundEntity(org.getId(), FundKind.LOAN, name, null, l.getId(), true, now));
                } else if (f != null && f.follow(name, active, now)) {
                    funds.saveAndFlush(f);
                }
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    private Map<Long, AllocationRule> ruleById(OrganizationEntity org) {
        Map<Long, AllocationRule> result = new HashMap<>();
        for (AllocationRuleEntity r : rules.findByOrganisationIdOrderByNameAsc(org.getId())) {
            result.put(r.getId(), r.toDomain(org.currencyUnit()));
        }
        return result;
    }

    /** Instalments of the loans due in a month: loan id → total. */
    private Map<Long, Long> monthInstalments(OrganizationEntity org, YearMonth month) {
        Map<Long, Long> result = new HashMap<>();
        for (LoanInstalmentEntity i : instalments.findByOrganisationIdOrderByLoanIdAscSeqAsc(org.getId())) {
            if (YearMonth.from(i.getDueDate()).equals(month)) {
                result.merge(i.getLoanId(), i.getTotal(), Long::sum);
            }
        }
        return result;
    }

    private FundEntity fund(OrganizationEntity org, long id) {
        return funds.findByIdAndOrganisationId(id, org.getId())
                .orElseThrow(() -> ValidationException.of(FieldError.of("fundId", "fund.unknown")));
    }

    private void requireRead() {
        if (!access.roleCanEdit(ModuleArea.FUNDS)) {
            throw new AccessDeniedException("Funds are read by the owner and the accountant");
        }
    }

    private static int order(FundKind kind) {
        return switch (kind) {
            case PAYROLL -> 0;
            case LOAN -> 1;
            case PROVISION -> 2;
        };
    }

    private static String cut(String s) {
        return s.length() > 80 ? s.substring(0, 80) : s;
    }

    private static long n(Object value) {
        return value == null ? 0 : ((Number) value).longValue();
    }

    /** A vehicle in service (the fixed provision per vehicle counts these). */
    private static boolean inService(VehicleEntity v) {
        return v.getStatus() == VehicleStatus.ACTIVE;
    }
}
