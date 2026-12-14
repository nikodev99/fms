package org.gu.fms.server.fund;

import org.gu.fms.domain.allocation.AllocationBasis;
import org.gu.fms.domain.allocation.AllocationPurpose;
import org.gu.fms.domain.allocation.AllocationRule;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.Percent;
import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.driver.Driver;
import org.gu.fms.domain.driver.Driver.DriverStatus;
import org.gu.fms.domain.employee.Employee;
import org.gu.fms.domain.finance.SystemCategory;
import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.domain.finance.TransactionNature;
import org.gu.fms.domain.finance.TransactionSource;
import org.gu.fms.domain.fund.*;
import org.gu.fms.domain.loan.LoanStatus;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.domain.payroll.PayrollCalculator;
import org.gu.fms.domain.payroll.PayrollContribution;
import org.gu.fms.domain.vehicle.VehicleStatus;
import org.gu.fms.server.allocation.AllocationPlanRules;
import org.gu.fms.server.allocation.AllocationRuleEntity;
import org.gu.fms.server.allocation.AllocationRuleRepository;
import org.gu.fms.server.collection.CollectionEntryRepository;
import org.gu.fms.server.collection.DailyPointEntity;
import org.gu.fms.server.collection.DailyPointRepository;
import org.gu.fms.server.driver.DriverEntity;
import org.gu.fms.server.driver.DriverRepository;
import org.gu.fms.server.employee.EmployeeService;
import org.gu.fms.server.finance.*;
import org.gu.fms.server.fund.api.FundViews;
import org.gu.fms.server.loan.*;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.payroll.PayrollContributionRepository;
import org.gu.fms.server.payroll.PayslipEntity;
import org.gu.fms.server.payroll.PayslipRepository;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.crud.DisplayFormats;
import org.gu.fms.server.platform.crud.Inputs;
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
 * Envelopes ("GL", ADR SaaS-009, reviewed by ADR SaaS-010 on 12/12/2026, Standard): labels on the real cash. The money
 * stays in Cash, Mobile Money and the banks; what no envelope holds is the owner's (what he can withdraw).
 * <ul>
 *   <li>By default,: Salaries, Taxes and the owner's; one per provision rule (not those that salaries, taxes, loans and
 *       the owner's income now cover), one per loan (with {@code advanced_loans}).</li>
 *   <li>What an envelope is <b>owed</b> (dues, {@link FundDueEntity}) is apart from what it <b>receives</b>: only
 *       validated collections fill them, never more than received ({@link FundAllocator}). Each commission and its
 *       employer charges come out of the collection of its own driver, a vehicle's loan out of that vehicle's; the
 *       common rest pays Salaries → Taxes → loans without vehicle → provisions, then the owner. What is not received
 *       is carried to the next collections and an alert asks to review the provisions.</li>
 *   <li>Fixed parts (fixed salaries and their charges, company taxes, instalments, fixed provisions) are owed every
 *       calendar day, created at the first validation of a day with the days missed since.</li>
 *   <li>A validated payslip regularises: its withholdings go from Salaries to Taxes, the gap between what was owed and
 *       the payslip is owed again (deficit) or given back to the owner (surplus), and noted in the gaps register
 *       (information only: the treasury is never touched).</li>
 *   <li>Used by the outflows: the envelope chosen by the owner or accountant ({@link FundChoice}), otherwise Salaries
 *       for a salary or an advance, the loan's for an instalment, the category's, else the owner's. A reversal gives
 *       the money back. An outflow is never refused for lack of money: the envelope goes negative and an alert says
 *       so.</li>
 * </ul>
 * Without the feature (Basic, or after a downgrade) nothing is written; Basic sees what to set aside for the month.
 */
@Service
@Transactional(readOnly = true)
public class FundService implements LedgerListener {

    static final String AUDIT_TYPE = "fund";
    /** Days of fixed dues caught up at most when no point was validated for a while. */
    static final int CATCH_UP_DAYS = 92;
    /** Provision purposes that the computed envelopes now cover: no envelope of their own (ADR SaaS-010). */
    static final Set<AllocationPurpose> COMPUTED_PURPOSES = AllocationPlanRules.COMPUTED_PURPOSES;
    
    /* Delivered categories linked by default when Salaries and Taxes are created (V5 names; changeable). */
    /**
     * Default GL of the categories, set when the GL is created and only where no GL is chosen (ADR SaaS-012):
     * salaries and advances → Salaires, payroll charges and taxes → Taxes, instalments → Emprunts; everything else
     * the owner's. System categories by code, delivered ones by name. The fees withheld at a disbursement stay the
     * owner's: paid from the loan received, they are never owed to the Emprunts GL.
     */
    static final Set<String> PAYROLL_CODES = Set.of(SystemCategory.NET_SALARY.code(),
            SystemCategory.SALARY_ADVANCE.code());
    static final List<String> PAYROLL_CATEGORIES = List.of("Salaires des mois antérieurs au démarrage");
    static final Set<String> TAX_CODES = Set.of();
    static final List<String> TAX_CATEGORIES = List.of("Charges sociales et ITS versés", "Impôts et taxes");
    static final Set<String> LOAN_CODES = Set.of(SystemCategory.LOAN_PRINCIPAL.code(),
            SystemCategory.LOAN_INTEREST.code(), SystemCategory.LOAN_INSURANCE.code());

    private final FundRepository funds;
    private final FundEntryRepository entries;
    private final FundAllocationRepository allocations;
    private final FundDueRepository dues;
    private final FundRegularisationRepository regularisations;
    private final AllocationRuleRepository rules;
    private final CompanyTaxService companyTaxes;
    private final LoanRepository loans;
    private final LoanInstalmentRepository instalments;
    private final LoanVehicleRepository loanVehicles;
    private final TransactionCategoryRepository categories;
    private final FinancialAccountRepository accounts;
    private final DriverRepository drivers;
    private final EmployeeService employees;
    private final PayslipRepository payslips;
    private final PayrollContributionRepository contributions;
    private final CollectionEntryRepository collections;
    private final DailyPointRepository points;
    private final VehicleRepository vehicles;
    private final Ledger ledger;
    private final OrganizationService organisations;
    private final SettingsAccess access;
    private final AuditLog audit;
    private final Clock clock;
    private final FundPolicyService policy;

    public FundService(FundRepository funds, FundEntryRepository entries, FundAllocationRepository allocations,
                       FundDueRepository dues, FundRegularisationRepository regularisations,
                       AllocationRuleRepository rules, CompanyTaxService companyTaxes, LoanRepository loans,
                       LoanInstalmentRepository instalments, LoanVehicleRepository loanVehicles,
                       TransactionCategoryRepository categories, FinancialAccountRepository accounts,
                       DriverRepository drivers, EmployeeService employees, PayslipRepository payslips,
                       PayrollContributionRepository contributions, CollectionEntryRepository collections,
                       DailyPointRepository points, VehicleRepository vehicles, Ledger ledger,
                       OrganizationService organisations, SettingsAccess access, AuditLog audit, Clock clock,
                       FundPolicyService policy) {
        this.funds = funds;
        this.entries = entries;
        this.allocations = allocations;
        this.dues = dues;
        this.regularisations = regularisations;
        this.rules = rules;
        this.companyTaxes = companyTaxes;
        this.loans = loans;
        this.instalments = instalments;
        this.loanVehicles = loanVehicles;
        this.categories = categories;
        this.accounts = accounts;
        this.drivers = drivers;
        this.employees = employees;
        this.payslips = payslips;
        this.contributions = contributions;
        this.collections = collections;
        this.points = points;
        this.vehicles = vehicles;
        this.ledger = ledger;
        this.organisations = organisations;
        this.access = access;
        this.audit = audit;
        this.clock = clock;
        this.policy = policy;
    }

    // ------------------------------------------------------------------ entitlement

    /**
     * The collections fund the loans through the Emprunts GL (ADR SaaS-013): true unless the owner switched it off
     * (Settings › Provisions); off, the GL is inactive — no due, no share, no alert, instalments paid by the owner's.
     */
    boolean loansFunded(OrganizationEntity org) {
        return policy == null || policy.loansFunded(org.getId());
    }

    /** How the collections are shared out (ADR SaaS-014): DAY_DUES unless the owner chose another mode. */
    DistributionMode mode(OrganizationEntity org) {
        return policy == null ? DistributionMode.PRIORITY : policy.distribution(org.getId());
    }

    public boolean enabled() {
        return access.hasFeature(FmsFeatures.FUND_ACCOUNTING);
    }

    private boolean loansEnabled() {
        return enabled() && access.hasFeature(FmsFeatures.ADVANCED_LOANS);
    }

    // ------------------------------------------------------------------ reading

    /**
     * Access to the envelopes (ADR SaaS-011 §4): open with the feature; without it, readable and frozen if the
     * organisation used them before (Standard then downgraded), locked otherwise.
     */
    public FundViews.FundsStatus status() {
        requireRead();
        OrganizationEntity org = organisations.current();
        if (enabled()) {
            return new FundViews.FundsStatus(true, true, null);
        }
        boolean history = funds.existsByOrganisationId(org.getId());
        return new FundViews.FundsStatus(false, history, history ? entries.lastDate(org.getId()) : null);
    }

    /** Reading the envelopes: the feature, or envelopes left from a former Standard plan (frozen, read only). */
    private void requireOpen(OrganizationEntity org) {
        if (!enabled() && !funds.existsByOrganisationId(org.getId())) {
            access.requireFeature(FmsFeatures.FUND_ACCOUNTING);
        }
    }

    /**
     * Envelopes with their balance and the month's movements; the owner's, the consolidated cash, the month's plan
     * (Standard only). Without the feature, frozen: what was written under Standard, nothing shared out or spent since.
     */
    @Transactional
    public FundViews.FundsView overview(String monthText) {
        requireRead();
        OrganizationEntity org = organisations.current();
        requireOpen(org);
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
            long[] m = moves.computeIfAbsent(n(row[0]), _ -> new long[4]);
            long amount = n(row[2]);
            switch (FundEntryKind.valueOf((String) row[1])) {
                case ALLOCATION -> m[0] += amount;
                case SPENDING, REVERSAL -> m[1] -= amount;
                case TRANSFER -> m[2] += amount;
                case WITHHOLDING, RELEASE -> m[3] += amount;
            }
        }
        Map<Long, Long> owedOfMonth = sums(dues.owedBetween(org.getId(), month.atDay(1), month.atEndOfMonth()));
        Map<Long, Long> backlog = backlogMinor(org);
        Map<Long, List<Long>> mapped = new HashMap<>();
        List<FundViews.CategoryLink> outflowCategories = new ArrayList<>();
        for (TransactionCategoryEntity c : categories.findByOrganisationIdOrderByDirectionAscSystemDescNameAsc(org.getId())) {
            if (c.getFundId() != null) {
                mapped.computeIfAbsent(c.getFundId(), _ -> new ArrayList<>()).add(c.getId());
            }
            if (c.getDirection() == TransactionDirection.OUTFLOW && c.getNature() != TransactionNature.TRANSFER) {
                outflowCategories.add(new FundViews.CategoryLink(c.getId(), c.getName(), c.getFundId()));
            }
        }
        Map<Long, AllocationRule> ruleById = ruleById(org);
        List<FundViews.FundView> rows = new ArrayList<>();
        long reserved = 0;
        long backlogTotal = 0;
        for (FundEntity f : funds.findByOrganisationIdOrderByIdAsc(org.getId())) {
            long balance = balances.getOrDefault(f.getId(), 0L);
            reserved += balance;
            long late = f.isActive() ? backlog.getOrDefault(f.getId(), 0L) : 0;
            backlogTotal += late;
            long[] m = moves.getOrDefault(f.getId(), new long[4]);
            AllocationRule rule = f.getAllocationRuleId() == null ? null : ruleById.get(f.getAllocationRuleId());
            rows.add(new FundViews.FundView(f.getId(), f.getKind(), f.getNumber(), f.getName(), f.isActive(),
                    f.getAllocationRuleId(), rule == null ? null : rule.basis(), rule == null ? null : rule.purpose(),
                    balance, owedOfMonth.getOrDefault(f.getId(), 0L), m[0], m[1], m[2], m[3], late,
                    balance < 0, mapped.getOrDefault(f.getId(), List.of()),
                    f.getKind() == FundKind.LOAN ? loanParts(org, month) : List.of()));
        }
        rows.sort(Comparator.comparingInt(a -> order(a.kind())));
        long consolidated = consolidated(org);
        return new FundViews.FundsView(enabled, loansEnabled(), month.toString(), FundNumbers.OWNER, consolidated,
                reserved, consolidated - reserved, backlogTotal, rows, enabled ? plan(org, month) : List.of(),
                outflowCategories, org.getCurrency());
    }

    /**
     * The loans of the Emprunts GL with their own figures of the month: each active loan, and any other that still
     * holds money or moved this month.
     */
    private List<FundViews.FundPart> loanParts(OrganizationEntity org, YearMonth month) {
        Map<Long, Long> owed = sums(dues.owedByLoanBetween(org.getId(), month.atDay(1), month.atEndOfMonth()));
        Map<Long, Long> balance = sums(entries.loanBalances(org.getId()));
        Map<Long, Long> late = loanBacklogMinor(org);
        Map<Long, long[]> moves = new HashMap<>();
        for (Object[] row : entries.loanMovements(org.getId(), month.atDay(1), month.atEndOfMonth())) {
            long[] m = moves.computeIfAbsent(n(row[0]), _ -> new long[2]);
            long amount = n(row[2]);
            switch (FundEntryKind.valueOf((String) row[1])) {
                case ALLOCATION -> m[0] += amount;
                case SPENDING, REVERSAL -> m[1] -= amount;
                default -> {
                }
            }
        }
        List<FundViews.FundPart> result = new ArrayList<>();
        List<LoanEntity> all = new ArrayList<>(loans.findByOrganisationIdOrderByIdDesc(org.getId()));
        all.sort((x, y) -> Long.compare(x.getId(), y.getId()));
        for (LoanEntity l : all) {
            long[] m = moves.getOrDefault(l.getId(), new long[2]);
            long b = balance.getOrDefault(l.getId(), 0L);
            long o = owed.getOrDefault(l.getId(), 0L);
            long k = late.getOrDefault(l.getId(), 0L);
            if (l.getStatus() == LoanStatus.ACTIVE || b != 0 || o != 0 || m[0] != 0 || m[1] != 0 || k != 0) {
                result.add(new FundViews.FundPart(l.getId(),
                        cut("Emprunt " + l.toDomain(org.currencyUnit(), List.of()).label()), o, m[0], m[1], b, k));
            }
        }
        return result;
    }

    /** Movements of an envelope over [from, to], newest first. */
    public List<FundViews.EntryView> entries(long fundId, LocalDate from, LocalDate to) {
        requireRead();
        OrganizationEntity org = organisations.current();
        requireOpen(org);
        FundEntity fund = fund(org, fundId);
        Map<Long, String> names = names(org);
        return entries.findByOrganisationIdAndFundIdAndDateBetweenOrderByDateDescIdDesc(org.getId(), fund.getId(), from,
                        to).stream()
                .map(e -> new FundViews.EntryView(e.getId(), e.getDate(), e.getKind(), e.getAmount(), e.getBasis(),
                        e.getLabel(), e.getTransactionId(), e.getPeerFundId() == null ? null : names.get(e.getPeerFundId()),
                        (e.getKind() == FundEntryKind.TRANSFER || e.getKind() == FundEntryKind.RELEASE)
                                && e.getPeerFundId() == null, e.getCreatedBy(), e.getCreatedAt()))
                .toList();
    }

    /** Gaps register of the payslips of the months [from, to] (information only). */
    public List<FundViews.GapView> gaps(String fromText, String toText) {
        requireRead();
        OrganizationEntity org = organisations.current();
        requireOpen(org);
        YearMonth from = ReportService.month("from", fromText);
        YearMonth to = ReportService.month("to", toText);
        Map<Long, String> names = names(org);
        Map<Long, String> payees = new HashMap<>();
        List<FundViews.GapView> result = new ArrayList<>();
        for (FundRegularisationEntity r : regularisations.findByOrganisationIdAndPeriodBetweenOrderByIdDesc(org.getId(),
                from.atDay(1), to.atDay(1))) {
            String payee = payees.computeIfAbsent(r.getPayslipId(), id -> payeeName(org, id));
            result.add(new FundViews.GapView(r.getId(), r.getPayslipId(), payee, YearMonth.from(r.getPeriod()).toString(),
                    r.getFundId(), names.get(r.getFundId()), r.getEstimated(), r.getActual(), r.getGap(),
                    r.getWithheld(), r.getReversalOfId() != null, r.getCreatedAt()));
        }
        return result;
    }

    /** Balance of every envelope (all, active or not). */
    public Map<Long, Long> balances(OrganizationEntity org) {
        return sums(entries.balances(org.getId()));
    }

    /** An envelope below zero, its shortfall formatted (alerts). */
    public record Shortfall(long fundId, String name, String shortfall) {
    }

    /** Envelopes below zero, for the members who read them. Empty without the feature. */
    public List<Shortfall> negative() {
        if (!enabled() || !access.roleCanEdit(ModuleArea.FUNDS)) {
            return List.of();
        }
        OrganizationEntity org = organisations.current();
        Map<Long, Long> balances = balances(org);
        List<Shortfall> result = new ArrayList<>();
        for (FundEntity f : funds.findByOrganisationIdOrderByIdAsc(org.getId())) {
            long b = balances.getOrDefault(f.getId(), 0L);
            if (b < 0 && f.isActive()) {
                result.add(new Shortfall(f.getId(), f.getName(), DisplayFormats.money(-b, org.currencyUnit())));
            }
        }
        return result;
    }

    /**
     * Owed for more than today and not received (decision of 12/12/2026: the collections do not cover what is shared
     * out, the owner reviews his provisions). Null when nothing is late, or without the feature.
     *
     * @return the amount formatted and the envelopes concerned
     */
    public Shortfall carriedOver() {
        if (!enabled() || !access.roleCanEdit(ModuleArea.FUNDS)) {
            return null;
        }
        OrganizationEntity org = organisations.current();
        if (mode(org) == DistributionMode.DAY_DUES) {
            // nothing is carried in this mode: what a day does not cover is written off (ADR SaaS-014)
            return null;
        }
        LocalDate today = organisations.today(org);
        Map<Long, Long> backlog = backlogMinor(org);
        Map<Long, Long> ofToday = sums(dues.owedBetween(org.getId(), today, today));
        long late = 0;
        List<String> names = new ArrayList<>();
        for (FundEntity f : funds.findByOrganisationIdOrderByIdAsc(org.getId())) {
            long older = backlog.getOrDefault(f.getId(), 0L) - Math.max(0, ofToday.getOrDefault(f.getId(), 0L));
            if (f.isActive() && older > 0) {
                late += older;
                names.add(f.getName());
            }
        }
        return late <= 0 ? null : new Shortfall(0, String.join(", ", names),
                DisplayFormats.money(late, org.currencyUnit()));
    }

    /**
     * What the Emprunts GL holds for a loan (its allocations less its instalments paid); null without the GL, or
     * when the collections do not fund the loans (the GL is off).
     */
    public Long loanFundBalance(OrganizationEntity org, long loanId) {
        if (funds.findFirstByOrganisationIdAndKind(org.getId(), FundKind.LOAN).filter(FundEntity::isActive).isEmpty()) {
            return null;
        }
        return sums(entries.loanBalances(org.getId())).getOrDefault(loanId, 0L);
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

    // ------------------------------------------------------------------ daily cash page

    /**
     * Where the collections of a day go: the validated part (written) and what the collections not validated yet would
     * give if validated now (simulated, nothing written). Collections at zero: every envelope at zero.
     */
    public FundViews.DayView day(String dateText) {
        requireRead();
        access.requireFeature(FmsFeatures.FUND_ACCOUNTING);
        OrganizationEntity org = organisations.current();
        LocalDate day = dateText == null || dateText.isBlank() ? organisations.today(org)
                : Inputs.date("date", dateText);
        CurrencyUnit cur = org.currencyUnit();
        Set<Long> validated = new HashSet<>();
        long validatedReceived = 0;
        for (DailyPointEntity p : points.findByOrganisationIdAndDateBetween(org.getId(), day, day)) {
            validated.add(p.getDriverId());
            validatedReceived += p.getReceived();
        }
        // written: allocations of the day's validated batches, per GL and per loan
        Map<Long, Long> allocated = new HashMap<>();
        Map<Long, Long> allocatedToLoan = new HashMap<>();
        for (FundEntryEntity e : entries.findByOrganisationIdAndKindAndDate(org.getId(), FundEntryKind.ALLOCATION, day)) {
            if (allocations.findById(e.getAllocationId()).map(a -> FundAllocationEntity.DAY.equals(a.getKind()))
                    .orElse(false)) {
                allocated.merge(e.getFundId(), e.getAmount(), Long::sum);
                if (e.getLoanId() != null) {
                    allocatedToLoan.merge(e.getLoanId(), e.getAmount(), Long::sum);
                }
            }
        }
        // simulated: collections not validated yet, as if validated now (with today's fixed shares if not given yet)
        Map<Long, DriverEntity> driverById = driverById(org);
        List<FundAllocator.Collection> pending = collectionsOf(org, day, driverById,
                id -> !validated.contains(id));
        Targets t = targets(org, day, false);
        DistributionMode mode = mode(org);
        FundAllocator.Result simulated = null;
        long backlogBefore = 0;
        if (t != null) {
            List<FundAllocator.Due> extra = allocations.existsByOrganisationIdAndDateAndKindAndFirstOfDayTrue(
                    org.getId(), day, FundAllocationEntity.DAY) ? List.of() : fixedDuesSince(org, day, t);
            Owing owing = owing(org, day, t.loanFund(), extra, mode);
            for (Map<Long, Money> m : List.of(owing.day(), owing.dayLoans(), owing.late(), owing.lateLoans())) {
                if (mode == DistributionMode.DAY_DUES && (m == owing.late() || m == owing.lateLoans())) {
                    continue;
                }
                for (Money v : m.values()) {
                    backlogBefore += v.minor();
                }
            }
            simulated = FundAllocator.allocate(new FundAllocator.Input(pending, t.payroll(), t.tax(), t.loanFund(),
                    t.loans(), t.provisions(), owing.day(), owing.dayLoans(), owing.late(), owing.lateLoans(), mode,
                    cur));
        }
        Map<Long, String> loanLabels = loanLabels(org);
        List<FundViews.DayFund> rows = new ArrayList<>();
        long allocatedTotal = 0;
        long pendingFunded = 0;
        for (FundEntity f : funds.findByOrganisationIdOrderByIdAsc(org.getId())) {
            long a = allocated.getOrDefault(f.getId(), 0L);
            long p = simulated == null ? 0 : simulated.fundedTo(f.getId()).minor();
            long remaining = simulated == null ? 0
                    : simulated.backlogAfter().getOrDefault(f.getId(), Money.zero(cur)).minor();
            List<FundViews.DayPart> parts = new ArrayList<>();
            if (f.getKind() == FundKind.LOAN) {
                Set<Long> loanIds = new java.util.TreeSet<>(allocatedToLoan.keySet());
                if (t != null) {
                    t.loans().forEach(l -> loanIds.add(l.loanId()));
                }
                for (Long loan : loanIds) {
                    long la = allocatedToLoan.getOrDefault(loan, 0L);
                    long lp = simulated == null ? 0 : simulated.fundedToLoan(loan).minor();
                    long lr = simulated == null ? 0
                            : simulated.loanBacklogAfter().getOrDefault(loan, Money.zero(cur)).minor();
                    parts.add(new FundViews.DayPart(loan, loanLabels.getOrDefault(loan, "#" + loan), la + lp + lr, la,
                            lp, lr));
                }
            }
            if (f.isActive() || a != 0 || p != 0) {
                rows.add(new FundViews.DayFund(f.getId(), f.getNumber(), f.getName(), f.getKind(), a + p + remaining, a,
                        p, remaining, parts));
            }
            allocatedTotal += a;
            pendingFunded += p;
        }
        rows.sort(Comparator.comparingInt(x -> order(x.kind())));
        long pendingReceived = simulated == null ? 0 : simulated.collections().minor();
        long toOwnerValidated = Math.max(0, validatedReceived - allocatedTotal);
        long toOwnerPending = pendingReceived - pendingFunded;
        rows.add(new FundViews.DayFund(null, FundNumbers.OWNER, "Propriétaire", null,
                toOwnerValidated + toOwnerPending, toOwnerValidated, toOwnerPending, 0, List.of()));
        // drivers: the validated ones with their day, the others with what their collection pays first
        Map<Long, long[]> byDriver = new LinkedHashMap<>();
        if (simulated != null) {
            for (FundAllocator.CollectionSplit s : simulated.splits()) {
                long[] v = byDriver.computeIfAbsent(s.driverId(), _ -> new long[4]);
                v[0] += s.received().minor();
                v[1] += s.payroll().minor();
                v[2] += s.tax().minor();
                v[3] += s.vehiclePot().minor();
            }
        }
        List<FundViews.DayDriver> people = new ArrayList<>();
        for (DailyPointEntity p : points.findByOrganisationIdAndDateBetween(org.getId(), day, day)) {
            DriverEntity d = driverById.get(p.getDriverId());
            people.add(new FundViews.DayDriver(p.getDriverId(), d == null ? "#" + p.getDriverId()
                    : d.toDomain(cur).displayName(), p.getReceived(), true, 0, 0, 0));
        }
        byDriver.forEach((id, v) -> {
            DriverEntity d = driverById.get(id);
            people.add(new FundViews.DayDriver(id, d == null ? "#" + id : d.toDomain(cur).displayName(), v[0], false,
                    v[1], v[2], v[3]));
        });
        return new FundViews.DayView(day, validatedReceived, pendingReceived, rows, people, backlogBefore, mode,
                org.getCurrency());
    }

    // ------------------------------------------------------------------ month plan (every plan)

    /**
     * What each envelope should receive over the month, whatever the plan (Basic: the only view, no envelope is
     * written): fixed parts of every day of the month, commissions and charges on the month's collections so far,
     * provisions in % of them, the month's instalments.
     */
    List<FundViews.PlanLine> plan(OrganizationEntity org, YearMonth month) {
        CurrencyUnit cur = org.currencyUnit();
        List<FundViews.PlanLine> lines = new ArrayList<>();
        long[] payroll = new long[2];   // fixed, commission
        long[] tax = new long[3];       // employer fixed, employer commission, company taxes
        List<PayrollContribution> contribs = contributions(org);
        Map<Long, DriverEntity> driverById = driverById(org);
        // collections of the month so far, per driver
        Map<Long, Long> received = new HashMap<>();
        for (Object[] row : collections.byDriver(org.getId(), month.atDay(1), month.atEndOfMonth())) {
            received.merge(n(row[0]), n(row[1]), Long::sum);
        }
        long collected = 0;
        long commissionAndCharges = 0;
        for (Map.Entry<Long, Long> e : received.entrySet()) {
            long r = Math.max(0, e.getValue());
            collected += r;
            DriverEntity entity = driverById.get(e.getKey());
            if (entity == null) {
                continue;
            }
            Driver d = entity.toDomain(cur);
            if (d.payScheme() != null && d.payScheme().hasCommission() && d.commissionRate() != null) {
                Money commission = Money.of(r, cur).percent(d.commissionRate().value(), java.math.RoundingMode.HALF_UP);
                Money charges = commission.percent(PayrollCalculator.employerRate(contribs, d, month.atDay(1)).value(),
                        java.math.RoundingMode.HALF_UP);
                payroll[1] += commission.minor();
                tax[1] += charges.minor();
                commissionAndCharges += commission.minor() + charges.minor();
            }
        }
        Map<Long, Long> provisionFixed = new HashMap<>();
        long loansOfMonth = 0;
        List<FundAllocator.ProvisionTarget> provisions = new ArrayList<>();
        long pseudo = -1;
        Map<Long, AllocationRule> pseudoRules = new HashMap<>();
        Map<Long, Long> scopes = provisionVehicles(org);
        for (AllocationRule r : ruleById(org).values()) {
            if (r.active() && !COMPUTED_PURPOSES.contains(r.purpose()) && r.purpose() != AllocationPurpose.OWNER_INCOME) {
                provisions.add(new FundAllocator.ProvisionTarget(pseudo, r, scopes.get(r.id())));
                pseudoRules.put(pseudo, r);
                pseudo--;
            }
        }
        // a provision of one vehicle: on that vehicle's collections of the month
        Map<Long, Long> collectedByVehicle = new HashMap<>();
        for (Object[] row : collections.byDriverAndVehicle(org.getId(), month.atDay(1), month.atEndOfMonth())) {
            collectedByVehicle.merge(n(row[1]), n(row[2]), Long::sum);
        }
        // loans: the month's instalments, by daily share
        List<FundAllocator.LoanDue> instalmentsDue = loansEnabled() && loansFunded(org) ? loanDues(org, month)
                : List.of();
        int inService = vehiclesInService(org);
        List<CompanyTax> taxes = companyTaxes.active(org);
        for (LocalDate d = month.atDay(1); !d.isAfter(month.atEndOfMonth()); d = d.plusDays(1)) {
            List<FundAllocator.Due> fixed = FundAllocator.fixedDues(new FundAllocator.FixedInput(d, 1, 2, 3L,
                    payees(org, d, driverById, contribs, Set.of()), taxes, instalmentsDue, provisions, inService, cur));
            for (FundAllocator.Due due : fixed) {
                switch (due.basis()) {
                    case FundAllocator.BASIS_FIXED_SALARY -> payroll[0] += due.amount().minor();
                    case FundAllocator.BASIS_EMPLOYER_FIXED -> tax[0] += due.amount().minor();
                    case FundAllocator.BASIS_COMPANY_TAX -> tax[2] += due.amount().minor();
                    case FundAllocator.BASIS_LOAN -> loansOfMonth += due.amount().minor();
                    default -> provisionFixed.merge(due.fundId(), due.amount().minor(), Long::sum);
                }
            }
        }
        lines.add(new FundViews.PlanLine("PAYROLL", "Salaires", payroll[0] + payroll[1], "fund.plan.payroll"));
        lines.add(new FundViews.PlanLine("TAX", "Taxes", tax[0] + tax[1] + tax[2], "fund.plan.tax"));
        if (loansOfMonth > 0) {
            lines.add(new FundViews.PlanLine("LOAN", "Emprunts", loansOfMonth, "fund.plan.loans"));
        }
        long net = Math.max(0, collected - commissionAndCharges);
        for (FundAllocator.ProvisionTarget p : provisions) {
            AllocationRule r = pseudoRules.get(p.fundId());
            long amount = provisionFixed.getOrDefault(p.fundId(), 0L);
            if (r.basis() != null && r.basis().isPercentage() && r.rate() != null) {
                boolean gross = r.basis() == AllocationBasis.COLLECTIONS_PERCENT;
                long base = gross ? collected : net;
                if (p.vehicleId() != null) {
                    // estimate: the vehicle's collections, after the fleet's share of commissions and charges
                    long own = collectedByVehicle.getOrDefault(p.vehicleId(), 0L);
                    base = gross || collected == 0 ? own : java.math.BigDecimal.valueOf(own)
                            .multiply(java.math.BigDecimal.valueOf(net))
                            .divide(java.math.BigDecimal.valueOf(collected), 0, java.math.RoundingMode.HALF_UP)
                            .longValueExact();
                }
                amount += Money.of(base, cur).percent(r.rate().value(), java.math.RoundingMode.HALF_UP).minor();
            }
            lines.add(new FundViews.PlanLine("PROVISION", r.name(), amount,
                    "fund.basis." + (r.basis() == null ? "dues" : r.basis().name())));
        }
        return lines;
    }

    // ------------------------------------------------------------------ owner's decisions

    /**
     * Moves money between two envelopes, or from / to the owner's ({@code null}). Never more than the source holds.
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

    /** Categories of outflows paid by default by a provision's envelope (Settings › Provisions), created if needed. */
    @Transactional
    public FundViews.FundsView ruleCategories(long ruleId, List<Long> categoryIds) {
        requireCoverEdit();
        OrganizationEntity org = organisations.current();
        sync(org);
        FundEntity fund = funds.findByOrganisationIdOrderByIdAsc(org.getId()).stream()
                .filter(f -> Long.valueOf(ruleId).equals(f.getAllocationRuleId())).findFirst()
                .orElseThrow(() -> ValidationException.of(FieldError.of("categoryIds", "fund.rule.computed")));
        cover(org, fund, categoryIds);
        return overview(null);
    }

    /** The envelope that pays one category by default (Settings › Categories); null = the owner's. */
    @Transactional
    public FundViews.FundsView coverCategory(long categoryId, Long fundId) {
        requireCoverEdit();
        OrganizationEntity org = organisations.current();
        sync(org);
        TransactionCategoryEntity c = categories.findByIdAndOrganisationId(categoryId, org.getId())
                .orElseThrow(() -> ValidationException.of(FieldError.of("categoryId", "fund.category.unknown")));
        checkCoverable(c);
        FundEntity fund = fundId == null ? null : fund(org, fundId);
        Long before = c.getFundId();
        Long after = fund == null ? null : fund.getId();
        if (before == null ? after != null : !before.equals(after)) {
            c.setFundId(after);
            categories.saveAndFlush(c);
            audit.updated("transaction_category", c.getId(), Map.of("fund", name(org, before)),
                    Map.of("fund", name(org, after)), null);
        }
        return overview(null);
    }

    private void cover(OrganizationEntity org, FundEntity fund, List<Long> categoryIds) {
        Set<Long> wanted = new HashSet<>(categoryIds == null ? List.of() : categoryIds);
        List<String> before = new ArrayList<>();
        List<String> after = new ArrayList<>();
        for (TransactionCategoryEntity c : categories.findByOrganisationIdOrderByDirectionAscSystemDescNameAsc(org.getId())) {
            boolean mine = fund.getId().equals(c.getFundId());
            if (mine) {
                before.add(c.getName());
            }
            if (wanted.contains(c.getId())) {
                checkCoverable(c);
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
    }

    private static void checkCoverable(TransactionCategoryEntity c) {
        if (c.getDirection() != TransactionDirection.OUTFLOW || c.getNature() == TransactionNature.TRANSFER) {
            throw ValidationException.of(FieldError.of("categoryIds", "fund.categories.outflowOnly", c.getName()));
        }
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
        Set<Long> ids = new HashSet<>();
        batch.forEach(v -> ids.add(v.driverId()));
        Map<Long, DriverEntity> driverById = driverById(org);
        List<FundAllocator.Collection> list = collectionsOf(org, day, driverById, ids::contains);
        long received = 0;
        for (FundAllocator.Collection c : list) {
            received += Math.max(0, c.received().minor());
        }
        Targets t = targets(org, day, true);
        boolean first = !allocations.existsByOrganisationIdAndDateAndKindAndFirstOfDayTrue(org.getId(), day,
                FundAllocationEntity.DAY);
        List<FundAllocator.Due> fixed = first ? fixedDuesSince(org, day, t) : List.of();
        DistributionMode mode = mode(org);
        Instant now = clock.instant();
        FundAllocationEntity allocation = allocations.saveAndFlush(new FundAllocationEntity(org.getId(), day,
                FundAllocationEntity.DAY, first, received, null, null, ledger.user(), now));
        if (first && mode == DistributionMode.DAY_DUES) {
            // what earlier days did not cover is not carried: written off before the day's dues are created
            Owing before = owing(org, day, t.loanFund(), List.of(), mode);
            before.late().forEach((fund, amount) -> dues.save(new FundDueEntity(org.getId(), fund, day,
                    FundDueEntity.WAIVED, -amount.minor(), "fund.basis.waived", allocation.getId(), null, null, null,
                    "Non couvert avant le " + day, ledger.user(), now)));
            before.lateLoans().forEach((loan, amount) -> dues.save(new FundDueEntity(org.getId(), t.loanFund(), day,
                    FundDueEntity.WAIVED, -amount.minor(), "fund.basis.waived", allocation.getId(), null, null, null,
                    "Non couvert avant le " + day, ledger.user(), now).forLoan(loan)));
            dues.flush();
        }
        for (FundAllocator.Due d : fixed) {
            saveDue(org, d, d.label() == null ? null : d.label(), allocation.getId(), now, dueDay(d, day));
        }
        dues.flush();
        Owing owing = owing(org, day, t.loanFund(), List.of(), mode);
        FundAllocator.Result r = FundAllocator.allocate(new FundAllocator.Input(list, t.payroll(), t.tax(),
                t.loanFund(), t.loans(), t.provisions(), owing.day(), owing.dayLoans(), owing.late(),
                owing.lateLoans(), mode, org.currencyUnit()));
        for (FundAllocator.Due d : r.dues()) {
            saveDue(org, d, null, allocation.getId(), now, day);
        }
        String label = "Point du " + day;
        Map<Long, String> loanLabels = loanLabels(org);
        for (FundAllocator.Funding f : r.fundings()) {
            String text = f.loanId() == null ? label : label + " — " + loanLabels.get(f.loanId());
            entries.save(new FundEntryEntity(org.getId(), f.fundId(), day, FundEntryKind.ALLOCATION, f.amount().minor(),
                    allocation.getId(), null, null, null, f.basis(), text, ledger.user(), now).forLoan(f.loanId()));
        }
        dues.flush();
        entries.flush();
    }

    /**
     * A higher mileage was recorded on a vehicle: the km provisions are owed their share, received from the next
     * collections (no effect without them).
     */
    @Transactional
    public void allocateKm(OrganizationEntity org, long vehicleId, LocalDate day, long previousKm, long newKm,
                           String registration) {
        long km = newKm - previousKm;
        if (km <= 0 || previousKm <= 0 || !enabled()) {
            return;
        }
        sync(org);
        Map<Long, AllocationRule> ruleById = ruleById(org);
        Map<Long, Long> scopes = provisionVehicles(org);
        List<FundAllocator.Due> owed = new ArrayList<>();
        for (FundEntity f : funds.findByOrganisationIdOrderByIdAsc(org.getId())) {
            AllocationRule r = f.getAllocationRuleId() == null ? null : ruleById.get(f.getAllocationRuleId());
            Long scope = r == null ? null : scopes.get(f.getAllocationRuleId());
            if (f.isActive() && r != null && (scope == null || scope == vehicleId)) {
                Money amount = FundAllocator.perKm(r, km, org.currencyUnit());
                if (amount.isPositive()) {
                    owed.add(new FundAllocator.Due(f.getId(), amount, "fund.basis.PER_KM", null, null,
                            km + " km — " + registration));
                }
            }
        }
        if (owed.isEmpty()) {
            return;
        }
        Instant now = clock.instant();
        FundAllocationEntity allocation = allocations.saveAndFlush(new FundAllocationEntity(org.getId(), day,
                FundAllocationEntity.KM, false, 0, vehicleId, km, ledger.user(), now));
        for (FundAllocator.Due d : owed) {
            saveDue(org, d, d.label(), allocation.getId(), now, day);
        }
        dues.flush();
    }

    // ------------------------------------------------------------------ payslips

    /**
     * A payslip was validated: its withholdings go from Salaries to Taxes, the gap between what Salaries and Taxes were
     * owed for this payee in the month and the payslip is owed again or given back to the owner, and noted in the gaps
     * register (information only). No effect without the feature.
     */
    @Transactional
    public void payslipValidated(OrganizationEntity org, PayslipEntity p) {
        if (!enabled()) {
            return;
        }
        sync(org);
        long payrollFund = funds.findFirstByOrganisationIdAndKind(org.getId(), FundKind.PAYROLL).orElseThrow().getId();
        long taxFund = funds.findFirstByOrganisationIdAndKind(org.getId(), FundKind.TAX).orElseThrow().getId();
        CurrencyUnit cur = org.currencyUnit();
        YearMonth period = p.getPeriod();
        Map<Long, Long> shares = sums(p.getDriverId() != null
                ? dues.driverShares(org.getId(), p.getDriverId(), period.atDay(1), period.atEndOfMonth())
                : dues.employeeShares(org.getId(), p.getEmployeeId(), period.atDay(1), period.atEndOfMonth()));
        long withheld = p.getEmployeeContributions() + p.getIts();
        List<FundAllocator.Regularisation> regs = FundAllocator.regularise(payrollFund, taxFund,
                Money.of(shares.getOrDefault(payrollFund, 0L), cur), Money.of(shares.getOrDefault(taxFund, 0L), cur),
                Money.of(p.getGross(), cur), Money.of(withheld, cur),
                Money.of(p.getShortageRecovered() + p.getOtherDebtRecovered(), cur),
                Money.of(p.getEmployerCharges(), cur));
        LocalDate today = organisations.today(org);
        Instant now = clock.instant();
        String who = payeeName(org, p.getId());
        String label = "Bulletin " + period + " — " + who;
        if (withheld != 0) {
            dues.save(new FundDueEntity(org.getId(), payrollFund, today, FundDueEntity.WITHHOLDING, -withheld,
                    "fund.basis.withheld", null, p.getId(), p.getDriverId(), p.getEmployeeId(), label, ledger.user(), now));
            dues.save(new FundDueEntity(org.getId(), taxFund, today, FundDueEntity.WITHHOLDING, withheld,
                    "fund.basis.withheld", null, p.getId(), p.getDriverId(), p.getEmployeeId(), label, ledger.user(), now));
        }
        for (FundAllocator.Regularisation r : regs) {
            if (!r.gap().isZero()) {
                dues.save(new FundDueEntity(org.getId(), r.fundId(), today, FundDueEntity.REGULARISATION,
                        r.gap().minor(), "fund.basis.regularisation", null, p.getId(), p.getDriverId(),
                        p.getEmployeeId(), label, ledger.user(), now));
            }
            regularisations.save(new FundRegularisationEntity(org.getId(), p.getId(), r.fundId(), period.atDay(1),
                    r.estimated().minor(), r.actual().minor(), r.fundId() == taxFund ? withheld : 0, null,
                    ledger.user(), now));
        }
        dues.flush();
        regularisations.flush();
        // the withholdings already received by Salaries move to Taxes; what Salaries did not receive yet is owed to
        // Taxes and paid by the next collections
        Map<Long, Long> owed = sums(dues.owed(org.getId()));
        Map<Long, Long> got = sums(dues.received(org.getId()));
        long payrollOver = got.getOrDefault(payrollFund, 0L) - owed.getOrDefault(payrollFund, 0L);
        long moved = Math.max(0, Math.min(withheld, payrollOver));
        if (moved > 0) {
            entries.save(FundEntryEntity.ofPayslip(org.getId(), payrollFund, today, FundEntryKind.WITHHOLDING, -moved,
                    p.getId(), taxFund, "Retenues — " + label, ledger.user(), now));
            entries.save(FundEntryEntity.ofPayslip(org.getId(), taxFund, today, FundEntryKind.WITHHOLDING, moved,
                    p.getId(), payrollFund, "Retenues — " + label, ledger.user(), now));
            entries.flush();
            got.merge(payrollFund, -moved, Long::sum);
            got.merge(taxFund, moved, Long::sum);
        }
        // a surplus (received more than owed) goes back to the owner
        for (long fund : List.of(payrollFund, taxFund)) {
            long over = got.getOrDefault(fund, 0L) - owed.getOrDefault(fund, 0L);
            if (over > 0) {
                entries.save(FundEntryEntity.ofPayslip(org.getId(), fund, today, FundEntryKind.RELEASE, -over, p.getId(),
                        null, "Écart rendu au propriétaire — " + label, ledger.user(), now));
            }
        }
        entries.flush();
    }

    /**
     * A validated payslip was cancelled: everything its regularisation wrote is taken back (opposite rows). Done even
     * without the feature, so that the history stays coherent.
     */
    @Transactional
    public void payslipCancelled(OrganizationEntity org, long payslipId) {
        List<FundRegularisationEntity> lines = regularisations.findByOrganisationIdAndPayslipIdAndReversalOfIdIsNull(
                org.getId(), payslipId);
        if (lines.isEmpty()) {
            return;
        }
        LocalDate today = organisations.today(org);
        Instant now = clock.instant();
        for (FundDueEntity d : dues.findByOrganisationIdAndPayslipIdOrderByIdAsc(org.getId(), payslipId)) {
            dues.save(new FundDueEntity(org.getId(), d.getFundId(), today, d.getKind(), -d.getAmount(), d.getBasis(),
                    null, payslipId, d.getDriverId(), d.getEmployeeId(), "Annulation du bulletin", ledger.user(), now));
        }
        for (FundEntryEntity e : entries.findByOrganisationIdAndPayslipIdOrderByIdAsc(org.getId(), payslipId)) {
            entries.save(FundEntryEntity.ofPayslip(org.getId(), e.getFundId(), today, e.getKind(), -e.getAmount(),
                    payslipId, e.getPeerFundId(), "Annulation — " + e.getLabel(), ledger.user(), now));
        }
        for (FundRegularisationEntity r : lines) {
            regularisations.save(new FundRegularisationEntity(org.getId(), payslipId, r.getFundId(), r.getPeriod(),
                    -r.getEstimated(), -r.getActual(), -r.getWithheld(), r.getId(), ledger.user(), now));
        }
        dues.flush();
        entries.flush();
        regularisations.flush();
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
        Long loan = fund.getKind() == FundKind.LOAN ? loanOfTransaction(org, t) : null;
        entries.saveAndFlush(new FundEntryEntity(org.getId(), fund.getId(), t.getDate(), FundEntryKind.SPENDING,
                -t.getAmount(), null, t.getId(), null, null, null, t.getLabel() == null ? "Sortie" : t.getLabel(),
                ledger.user(), clock.instant()).forLoan(loan));
    }

    /** The loan an outflow belongs to: an instalment's, or a disbursement's (its fees); null otherwise. */
    private Long loanOfTransaction(OrganizationEntity org, FinancialTransactionEntity t) {
        if (t.getSource() == TransactionSource.LOAN) {
            return loanOf(org, t.getSourceId());
        }
        if (t.getSource() == TransactionSource.LOAN_DISBURSEMENT) {
            return t.getSourceId();
        }
        return null;
    }

    @Override
    public void reversed(OrganizationEntity org, FinancialTransactionEntity original, FinancialTransactionEntity reversal) {
        entries.findFirstByOrganisationIdAndTransactionIdAndKind(org.getId(), original.getId(), FundEntryKind.SPENDING)
                .ifPresent(spent -> entries.saveAndFlush(new FundEntryEntity(org.getId(), spent.getFundId(),
                        reversal.getDate(), FundEntryKind.REVERSAL, -spent.getAmount(), null, reversal.getId(),
                        spent.getId(), null, null, "Contre-passation — " + spent.getLabel(), ledger.user(),
                        clock.instant()).forLoan(spent.getLoanId())));
    }

    /** A GL chosen by the user for an outflow: active (any outflow may be paid by any GL, ADR SaaS-012). */
    private void checkChoice(OrganizationEntity org, FundEntity fund, FinancialTransactionEntity t) {
        if (!fund.isActive()) {
            throw ValidationException.of(FieldError.of("fundId", "fund.inactive", fund.getName()));
        }
    }

    /**
     * The GL of the outflow's category (Settings › Categories: salaries and advances → Salaires, instalments →
     * Emprunts… by default, ADR SaaS-012); null = the owner's.
     */
    private FundEntity defaultFund(OrganizationEntity org, FinancialTransactionEntity t) {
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

    // ------------------------------------------------------------------ envelopes follow the rules and the loans

    /**
     * Creates the missing GLs: Salaires and Taxes, Emprunts (one for every loan, with {@code advanced_loans}), one per
     * provision rule that no computed GL covers; each default GL takes its default categories where none is chosen
     * ({@link #PAYROLL_CODES}…). Names and states of the provision GLs follow their rule. Never deletes one.
     */
    @Transactional
    public void sync(OrganizationEntity org) {
        Instant now = clock.instant();
        List<FundEntity> existing = funds.findByOrganisationIdOrderByIdAsc(org.getId());
        Set<String> taken = new HashSet<>();
        existing.forEach(f -> taken.add(f.getNumber()));
        Map<Long, FundEntity> byRule = new HashMap<>();
        Set<FundKind> kinds = new HashSet<>();
        for (FundEntity f : existing) {
            kinds.add(f.getKind());
            if (f.getAllocationRuleId() != null) {
                byRule.put(f.getAllocationRuleId(), f);
            }
        }
        if (!kinds.contains(FundKind.PAYROLL)) {
            FundEntity f = funds.saveAndFlush(new FundEntity(org.getId(), FundKind.PAYROLL,
                    FundNumbers.next(FundKind.PAYROLL, taken), "Salaires", null, true, now));
            linkDefaults(org, f, PAYROLL_CODES, PAYROLL_CATEGORIES);
        }
        if (!kinds.contains(FundKind.TAX)) {
            FundEntity f = funds.saveAndFlush(new FundEntity(org.getId(), FundKind.TAX,
                    FundNumbers.next(FundKind.TAX, taken), "Taxes", null, true, now));
            linkDefaults(org, f, TAX_CODES, TAX_CATEGORIES);
        }
        boolean loansFunded = loansFunded(org);
        if (!kinds.contains(FundKind.LOAN) && loansEnabled()) {
            FundEntity f = funds.saveAndFlush(new FundEntity(org.getId(), FundKind.LOAN,
                    FundNumbers.next(FundKind.LOAN, taken), "Emprunts", null, loansFunded, now));
            linkDefaults(org, f, LOAN_CODES, List.of());
        }
        // the Emprunts GL is on only while the collections fund the loans (Settings › Provisions)
        for (FundEntity f : existing) {
            if (f.getKind() == FundKind.LOAN && f.follow(f.getName(), loansFunded, now)) {
                funds.saveAndFlush(f);
            }
        }
        for (AllocationRuleEntity r : rules.findByOrganisationIdOrderByNameAsc(org.getId())) {
            AllocationRule rule = r.toDomain(org.currencyUnit());
            boolean computed = rule.purpose() == AllocationPurpose.OWNER_INCOME
                    || COMPUTED_PURPOSES.contains(rule.purpose());
            FundEntity f = byRule.get(r.getId());
            String name = cut(rule.name());
            if (f == null && !computed) {
                String number = FundNumbers.next(FundKind.PROVISION, taken);
                taken.add(number);
                funds.saveAndFlush(new FundEntity(org.getId(), FundKind.PROVISION, number, name, r.getId(),
                        rule.active(), now));
            } else if (f != null && f.follow(name, rule.active() && !computed, now)) {
                funds.saveAndFlush(f);
            }
        }
    }

    /** Links a default GL to its categories (system ones by code, delivered ones by name) where none is chosen. */
    private void linkDefaults(OrganizationEntity org, FundEntity fund, Set<String> codes, List<String> names) {
        for (TransactionCategoryEntity c : categories.findByOrganisationIdOrderByDirectionAscSystemDescNameAsc(org.getId())) {
            boolean match = c.getCode() != null ? codes.contains(c.getCode()) : names.contains(c.getName());
            if (c.getFundId() == null && match && c.getDirection() == TransactionDirection.OUTFLOW) {
                c.setFundId(fund.getId());
                categories.saveAndFlush(c);
            }
        }
    }

    // ------------------------------------------------------------------ share-out helpers

    /**
     * GLs a share-out needs; null if Salaires or Taxes do not exist (feature never used). {@code loanFund}: the
     * Emprunts GL (null without it, then no loan is owed anything); {@code loans}: its active loans with their
     * vehicles.
     */
    record Targets(long payroll, long tax, Long loanFund, List<FundAllocator.LoanTarget> loans,
                   List<FundAllocator.ProvisionTarget> provisions) {
    }

    private Targets targets(OrganizationEntity org, LocalDate day, boolean required) {
        Long payroll = null;
        Long tax = null;
        Long loanFund = null;
        List<FundAllocator.ProvisionTarget> provisions = new ArrayList<>();
        Map<Long, AllocationRule> ruleById = ruleById(org);
        Map<Long, Long> scopes = provisionVehicles(org);
        for (FundEntity f : funds.findByOrganisationIdOrderByIdAsc(org.getId())) {
            if (!f.isActive()) {
                continue;
            }
            switch (f.getKind()) {
                case PAYROLL -> payroll = f.getId();
                case TAX -> tax = f.getId();
                case LOAN -> loanFund = f.getId();
                case PROVISION -> {
                    AllocationRule r = ruleById.get(f.getAllocationRuleId());
                    if (r != null) {
                        provisions.add(new FundAllocator.ProvisionTarget(f.getId(), r,
                                scopes.get(f.getAllocationRuleId())));
                    }
                }
            }
        }
        if (payroll == null || tax == null) {
            if (required) {
                throw new IllegalStateException("Salaries and Taxes envelopes are created by sync");
            }
            return null;
        }
        List<FundAllocator.LoanTarget> loanTargets = new ArrayList<>();
        if (loanFund != null) {
            Map<Long, Set<Long>> vehiclesOfLoan = new HashMap<>();
            for (LoanVehicleEntity lv : loanVehicles.findByOrganisationId(org.getId())) {
                vehiclesOfLoan.computeIfAbsent(lv.getLoanId(), _ -> new HashSet<>()).add(lv.getVehicleId());
            }
            List<LoanEntity> active = new ArrayList<>(loans.findByOrganisationIdOrderByIdDesc(org.getId()));
            active.removeIf(l -> l.getStatus() != LoanStatus.ACTIVE);
            active.sort((x, y) -> Long.compare(x.getId(), y.getId()));
            for (LoanEntity l : active) {
                loanTargets.add(new FundAllocator.LoanTarget(l.getId(),
                        Set.copyOf(vehiclesOfLoan.getOrDefault(l.getId(), Set.of()))));
            }
        }
        return new Targets(payroll, tax, loanFund, loanTargets, provisions);
    }

    /**
     * Fixed dues of every calendar day since the last day that has them (at most {@value #CATCH_UP_DAYS} days back),
     * up to {@code day} included; each due carries its own day in its label ({@link #dueDay}).
     */
    private List<FundAllocator.Due> fixedDuesSince(OrganizationEntity org, LocalDate day, Targets t) {
        LocalDate last = allocations.lastFixedDay(org.getId());
        LocalDate from = last == null || !last.isBefore(day) ? day : last.plusDays(1);
        if (from.isBefore(day.minusDays(CATCH_UP_DAYS - 1L))) {
            from = day.minusDays(CATCH_UP_DAYS - 1L);
        }
        CurrencyUnit cur = org.currencyUnit();
        Map<Long, DriverEntity> driverById = driverById(org);
        List<PayrollContribution> contribs = contributions(org);
        List<CompanyTax> taxes = companyTaxes.active(org);
        int inService = vehiclesInService(org);
        List<FundAllocator.ProvisionTarget> fixedProvisions = t.provisions().stream()
                .filter(p -> p.rule().basis() != null && !p.rule().basis().isPercentage()).toList();
        Map<Long, String> loanLabels = loanLabels(org);
        List<FundAllocator.Due> result = new ArrayList<>();
        YearMonth monthOfDues = null;
        List<FundAllocator.LoanDue> loanDues = List.of();
        Set<String> settled = Set.of();
        for (LocalDate d = from; !d.isAfter(day); d = d.plusDays(1)) {
            YearMonth m = YearMonth.from(d);
            if (!m.equals(monthOfDues)) {
                monthOfDues = m;
                settled = settled(org, m);
                loanDues = t.loanFund() == null ? List.of() : loanDues(org, m);
            }
            for (FundAllocator.Due due : FundAllocator.fixedDues(new FundAllocator.FixedInput(d, t.payroll(), t.tax(),
                    t.loanFund(), payees(org, d, driverById, contribs, settled), taxes, loanDues, fixedProvisions,
                    inService, cur))) {
                String label = due.loanId() != null ? loanLabels.get(due.loanId()) : due.label();
                result.add(new FundAllocator.Due(due.fundId(), due.amount(), due.basis(), due.driverId(),
                        due.employeeId(), due.loanId(), d + (label == null ? "" : " " + label)));
            }
        }
        return result;
    }

    /**
     * The loans owed in a month (decision of 12/12/2026): an active loan is owed only in a month where one of its
     * instalments falls, the total of that month's instalments, by daily share.
     */
    private List<FundAllocator.LoanDue> loanDues(OrganizationEntity org, YearMonth month) {
        List<FundAllocator.LoanDue> result = new ArrayList<>();
        monthInstalments(org, month).forEach((loan, total) ->
                result.add(new FundAllocator.LoanDue(loan, Money.of(total, org.currencyUnit()))));
        result.sort((x, y) -> Long.compare(x.loanId(), y.loanId()));
        return result;
    }

    /** Instalments of the active loans falling in a month: loan id → total. */
    private Map<Long, Long> monthInstalments(OrganizationEntity org, YearMonth month) {
        Map<Long, Long> result = new HashMap<>();
        Set<Long> active = new HashSet<>();
        for (LoanEntity l : loans.findByOrganisationIdOrderByIdDesc(org.getId())) {
            if (l.getStatus() == LoanStatus.ACTIVE) {
                active.add(l.getId());
            }
        }
        for (LoanInstalmentEntity i : instalments.findByOrganisationIdOrderByLoanIdAscSeqAsc(org.getId())) {
            if (active.contains(i.getLoanId()) && YearMonth.from(i.getDueDate()).equals(month)) {
                result.merge(i.getLoanId(), i.getTotal(), Long::sum);
            }
        }
        return result;
    }

    /**
     * Provisions for one vehicle only (rule id → vehicle id), with the Premium {@code vehicle_provisions} feature;
     * without it every provision is the whole fleet's (ADR SaaS-013).
     */
    private Map<Long, Long> provisionVehicles(OrganizationEntity org) {
        Map<Long, Long> result = new HashMap<>();
        if (!access.hasFeature(FmsFeatures.VEHICLE_PROVISIONS)) {
            return result;
        }
        for (AllocationRuleEntity r : rules.findByOrganisationIdOrderByNameAsc(org.getId())) {
            if (r.getVehicleId() != null) {
                result.put(r.getId(), r.getVehicleId());
            }
        }
        return result;
    }

    /** Short label of every loan of the organisation. */
    private Map<Long, String> loanLabels(OrganizationEntity org) {
        Map<Long, String> result = new HashMap<>();
        for (LoanEntity l : loans.findByOrganisationIdOrderByIdDesc(org.getId())) {
            result.put(l.getId(), cut("Emprunt " + l.toDomain(org.currencyUnit(), List.of()).label()));
        }
        return result;
    }

    /** Owed and not received yet, per loan of the Emprunts GL (positive only). */
    private Map<Long, Long> loanBacklogMinor(OrganizationEntity org) {
        Map<Long, Long> owed = sums(dues.owedByLoan(org.getId()));
        Map<Long, Long> got = sums(dues.receivedByLoan(org.getId()));
        Map<Long, Long> result = new HashMap<>();
        owed.forEach((loan, amount) -> {
            long late = amount - got.getOrDefault(loan, 0L);
            if (late > 0) {
                result.put(loan, late);
            }
        });
        return result;
    }

    private Map<Long, Money> loanBacklog(OrganizationEntity org) {
        Map<Long, Money> result = new HashMap<>();
        loanBacklogMinor(org).forEach((loan, amount) -> result.put(loan, Money.of(amount, org.currencyUnit())));
        return result;
    }

    /** The day of a fixed due, read back from its label (written by {@link #fixedDuesSince}). */
    private static LocalDate dueDay(FundAllocator.Due d, LocalDate fallback) {
        if (d.label() != null && d.label().length() >= 10) {
            try {
                return LocalDate.parse(d.label().substring(0, 10));
            } catch (java.time.format.DateTimeParseException e) {
                return fallback;
            }
        }
        return fallback;
    }

    /** People paid a fixed salary on a day (drivers with a fixed part, employees), unless their month is settled. */
    private List<FundAllocator.FixedPayee> payees(OrganizationEntity org, LocalDate day, Map<Long, DriverEntity> drivers,
                                                  List<PayrollContribution> contribs, Set<String> settled) {
        CurrencyUnit cur = org.currencyUnit();
        List<FundAllocator.FixedPayee> result = new ArrayList<>();
        for (DriverEntity e : drivers.values()) {
            Driver d = e.toDomain(cur);
            if (e.getStatus() == DriverStatus.ACTIVE && d.payScheme() != null && d.payScheme().hasFixedPart()
                    && d.fixedSalary() != null && (d.hireDate() == null || !d.hireDate().isAfter(day))
                    && !settled.contains("D" + e.getId())) {
                result.add(new FundAllocator.FixedPayee(e.getId(), null, d.displayName(), d.fixedSalary(),
                        PayrollCalculator.employerCharges(contribs, d, day, d.fixedSalary())));
            }
        }
        for (Employee em : employees.employedOn(org, day)) {
            if (!settled.contains("E" + em.id())) {
                result.add(new FundAllocator.FixedPayee(null, em.id(), em.displayName(), em.monthlySalary(),
                        PayrollCalculator.employerCharges(contribs, em, day, em.monthlySalary())));
            }
        }
        return result;
    }

    /** Payees whose payslip of a month is validated or paid ("D" + driver id, "E" + employee id). */
    private Set<String> settled(OrganizationEntity org, YearMonth month) {
        Set<String> result = new HashSet<>();
        for (Object[] row : payslips.settled(org.getId(), month.atDay(1))) {
            if (row[0] != null) {
                result.add("D" + n(row[0]));
            }
            if (row[1] != null) {
                result.add("E" + n(row[1]));
            }
        }
        return result;
    }

    /**
     * Collections of a day per driver and vehicle, for the drivers kept: each with the driver's commission rate (none
     * if his month is settled) and his employer rate.
     */
    private List<FundAllocator.Collection> collectionsOf(OrganizationEntity org, LocalDate day,
                                                         Map<Long, DriverEntity> driverById,
                                                         java.util.function.LongPredicate keep) {
        CurrencyUnit cur = org.currencyUnit();
        List<PayrollContribution> contribs = contributions(org);
        Set<String> settled = settled(org, YearMonth.from(day));
        List<FundAllocator.Collection> result = new ArrayList<>();
        for (Object[] row : collections.ofDay(org.getId(), day)) {
            long driverId = n(row[0]);
            if (!keep.test(driverId)) {
                continue;
            }
            Long vehicleId = row[1] == null ? null : n(row[1]);
            DriverEntity e = driverById.get(driverId);
            Driver d = e == null ? null : e.toDomain(cur);
            boolean commission = d != null && d.payScheme() != null && d.payScheme().hasCommission()
                    && d.commissionRate() != null && !settled.contains("D" + driverId);
            Percent employer = d == null ? Percent.ZERO : PayrollCalculator.employerRate(contribs, d, day);
            result.add(new FundAllocator.Collection(driverId, vehicleId, Money.of(n(row[2]), cur),
                    commission ? d.commissionRate() : null, employer));
        }
        return result;
    }

    /**
     * What is owed, split into the day's dues and the late (ADR SaaS-014).
     *
     * @param day       per GL (Emprunts excepted): the shares dated since the last day validated before {@code day},
     *                  less what the collections of those days gave to them (not to the late); never more than what is
     *                  owed in all. In mode PRIORITY: everything owed
     * @param dayLoans  the same per loan
     * @param late      the rest of what is owed: earlier days, payslip gaps (empty in mode PRIORITY)
     * @param lateLoans the same per loan
     */
    record Owing(Map<Long, Money> day, Map<Long, Money> dayLoans, Map<Long, Money> late, Map<Long, Money> lateLoans) {
    }

    /** @param extra dues not written yet (the day's fixed shares, for the simulation of the daily cash page) */
    private Owing owing(OrganizationEntity org, LocalDate day, Long loanFund, List<FundAllocator.Due> extra,
                        DistributionMode mode) {
        CurrencyUnit cur = org.currencyUnit();
        Map<Long, Money> total = backlog(org, loanFund);
        Map<Long, Money> totalLoans = loanBacklog(org);
        Map<Long, Long> extraFunds = new HashMap<>();
        Map<Long, Long> extraLoans = new HashMap<>();
        for (FundAllocator.Due d : extra) {
            if (d.loanId() != null) {
                extraLoans.merge(d.loanId(), d.amount().minor(), Long::sum);
                totalLoans.merge(d.loanId(), d.amount(), Money::plus);
            } else {
                extraFunds.merge(d.fundId(), d.amount().minor(), Long::sum);
                total.merge(d.fundId(), d.amount(), Money::plus);
            }
        }
        if (mode == DistributionMode.PRIORITY) {
            return new Owing(total, totalLoans, new HashMap<>(), new HashMap<>());
        }
        LocalDate previous = allocations.lastDayBefore(org.getId(), day);
        LocalDate from = previous == null ? day.minusDays(CATCH_UP_DAYS - 1L) : previous.plusDays(1);
        Map<Long, Long> shares = sums(dues.sharesBetween(org.getId(), from, day));
        Map<Long, Long> given = sums(dues.dayReceivedBetween(org.getId(), from, day));
        Map<Long, Long> loanShares = sums(dues.loanSharesBetween(org.getId(), from, day));
        Map<Long, Long> loanGiven = sums(dues.dayLoanReceivedBetween(org.getId(), from, day));
        Owing result = new Owing(new HashMap<>(), new HashMap<>(), new HashMap<>(), new HashMap<>());
        split(total, shares, given, extraFunds, result.day(), result.late(), cur);
        split(totalLoans, loanShares, loanGiven, extraLoans, result.dayLoans(), result.lateLoans(), cur);
        return result;
    }

    private static void split(Map<Long, Money> total, Map<Long, Long> shares, Map<Long, Long> given,
                              Map<Long, Long> extra, Map<Long, Money> day, Map<Long, Money> late, CurrencyUnit cur) {
        total.forEach((key, owed) -> {
            long all = owed.minor();
            long ofDay = shares.getOrDefault(key, 0L) + extra.getOrDefault(key, 0L) - given.getOrDefault(key, 0L);
            ofDay = Math.max(0, Math.min(all, ofDay));
            if (ofDay > 0) {
                day.put(key, Money.of(ofDay, cur));
            }
            if (all - ofDay > 0) {
                late.put(key, Money.of(all - ofDay, cur));
            }
        });
    }

    /** Owed and not received yet, per GL except Emprunts (owed loan by loan: {@link #loanBacklog}). */
    private Map<Long, Money> backlog(OrganizationEntity org, Long loanFund) {
        Map<Long, Money> result = new HashMap<>();
        backlogMinor(org).forEach((fund, amount) -> {
            if (!fund.equals(loanFund)) {
                result.put(fund, Money.of(amount, org.currencyUnit()));
            }
        });
        return result;
    }

    /** Owed and not received yet, per GL (positive only); the Emprunts GL: the sum of its loans'. */
    private Map<Long, Long> backlogMinor(OrganizationEntity org) {
        Map<Long, Long> owed = sums(dues.owed(org.getId()));
        Map<Long, Long> got = sums(dues.received(org.getId()));
        Long loanFund = funds.findFirstByOrganisationIdAndKind(org.getId(), FundKind.LOAN).map(FundEntity::getId)
                .orElse(null);
        Map<Long, Long> result = new HashMap<>();
        owed.forEach((fund, amount) -> {
            long late = amount - got.getOrDefault(fund, 0L);
            if (late > 0 && !fund.equals(loanFund)) {
                result.put(fund, late);
            }
        });
        if (loanFund != null) {
            long loansLate = loanBacklogMinor(org).values().stream().mapToLong(Long::longValue).sum();
            if (loansLate > 0) {
                result.put(loanFund, loansLate);
            }
        }
        return result;
    }

    private void saveDue(OrganizationEntity org, FundAllocator.Due d, String label, long allocationId, Instant now,
                         LocalDate day) {
        dues.save(new FundDueEntity(org.getId(), d.fundId(), day, FundDueEntity.SHARE, d.amount().minor(), d.basis(),
                allocationId, null, d.driverId(), d.employeeId(), label, ledger.user(), now).forLoan(d.loanId()));
    }

    // ------------------------------------------------------------------ helpers

    private Map<Long, AllocationRule> ruleById(OrganizationEntity org) {
        Map<Long, AllocationRule> result = new LinkedHashMap<>();
        for (AllocationRuleEntity r : rules.findByOrganisationIdOrderByNameAsc(org.getId())) {
            result.put(r.getId(), r.toDomain(org.currencyUnit()));
        }
        return result;
    }

    private Map<Long, DriverEntity> driverById(OrganizationEntity org) {
        Map<Long, DriverEntity> result = new LinkedHashMap<>();
        for (DriverEntity d : drivers.findByOrganisationIdOrderByLastNameAscFirstNameAsc(org.getId())) {
            result.put(d.getId(), d);
        }
        return result;
    }

    private List<PayrollContribution> contributions(OrganizationEntity org) {
        return contributions.findByOrganisationIdOrderByCodeAscEffectiveFromDesc(org.getId()).stream()
                .map(c -> c.toDomain(org.currencyUnit())).toList();
    }

    private int vehiclesInService(OrganizationEntity org) {
        return (int) vehicles.findByOrganisationIdOrderByRegistrationAsc(org.getId()).stream()
                .filter(FundService::inService).count();
    }

    private String payeeName(OrganizationEntity org, long payslipId) {
        return payslips.findByIdAndOrganisationId(payslipId, org.getId()).map(p -> {
            if (p.getDriverId() != null) {
                return drivers.findByIdAndOrganisationId(p.getDriverId(), org.getId())
                        .map(d -> d.toDomain(org.currencyUnit()).displayName()).orElse("#" + p.getDriverId());
            }
            return employees.domain(org, p.getEmployeeId()).displayName();
        }).orElse("#" + payslipId);
    }

    private Map<Long, String> names(OrganizationEntity org) {
        Map<Long, String> names = new HashMap<>();
        funds.findByOrganisationIdOrderByIdAsc(org.getId()).forEach(f -> names.put(f.getId(), f.getName()));
        return names;
    }

    private String name(OrganizationEntity org, Long fundId) {
        return fundId == null ? "Propriétaire" : names(org).getOrDefault(fundId, "#" + fundId);
    }

    private FundEntity fund(OrganizationEntity org, long id) {
        return funds.findByIdAndOrganisationId(id, org.getId())
                .orElseThrow(() -> ValidationException.of(FieldError.of("fundId", "fund.unknown")));
    }

    private void requireRead() {
        if (!access.roleCanEdit(ModuleArea.FUNDS)) {
            throw new AccessDeniedException("Envelopes are read by the owner and the accountant");
        }
    }

    /** Which categories an envelope pays: the editors of the provisions (owner, accountant), with the feature. */
    private void requireCoverEdit() {
        access.requireEdit(SettingsSection.PROVISIONS);
        access.requireFeature(FmsFeatures.FUND_ACCOUNTING);
    }

    private static Map<Long, Long> sums(List<Object[]> rows) {
        Map<Long, Long> result = new HashMap<>();
        for (Object[] row : rows) {
            result.put(n(row[0]), n(row[1]));
        }
        return result;
    }

    private static int order(FundKind kind) {
        if (kind == null) {
            return 9;
        }
        return switch (kind) {
            case PAYROLL -> 0;
            case TAX -> 1;
            case LOAN -> 2;
            case PROVISION -> 3;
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
