package org.gu.fms.server.finance;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.finance.*;
import org.gu.fms.domain.money.Money;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.crud.DisplayFormats;
import org.gu.fms.server.platform.security.CurrentUser;
import org.gu.fms.server.settings.OperationsSettingsService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The ONLY writer of the cash ledger (desktop Ledger): collections, transfers, closings, payments of interventions,
 * direct entries. Every entry passes the same checks, in the caller's transaction:
 * <ul>
 *   <li>shared rules ({@link TransactionRules}) and a category of the right direction;</li>
 *   <li>active account, date neither before the start date or the account's opening, nor in a closed period;</li>
 *   <li>balance never negative at the end of any day from the entry on, unless the account allows an overdraft;</li>
 *   <li>nature copied from the category, author and time recorded, audit trace.</li>
 * </ul>
 * The account row is locked first ({@link FinancialAccountRepository#lock}), so the balance it checks cannot move.
 * The database repeats the essential rules (V8 triggers).
 */
@Component
public class Ledger {

    static final String AUDIT_TYPE = "financial_transaction";

    private final FinancialTransactionRepository transactions;
    private final FinancialAccountRepository accounts;
    private final TransactionCategoryRepository categories;
    private final CashClosingRepository closings;
    private final OperationsSettingsService operations;
    private final OrganizationService organisations;
    private final CurrentUser currentUser;
    private final AuditLog audit;
    private final Clock clock;
    /** Resolved at use: the funds service itself reads the ledger. */
    private final ObjectProvider<LedgerListener> listeners;

    public Ledger(FinancialTransactionRepository transactions, FinancialAccountRepository accounts,
                  TransactionCategoryRepository categories, CashClosingRepository closings,
                  OperationsSettingsService operations, OrganizationService organisations, CurrentUser currentUser,
                  AuditLog audit, Clock clock, ObjectProvider<LedgerListener> listeners) {
        this.listeners = listeners;
        this.transactions = transactions;
        this.accounts = accounts;
        this.categories = categories;
        this.closings = closings;
        this.operations = operations;
        this.organisations = organisations;
        this.currentUser = currentUser;
        this.audit = audit;
        this.clock = clock;
    }

    public LocalDate today(OrganizationEntity org) {
        return organisations.today(org);
    }

    public String user() {
        return currentUser.name();
    }

    /** Adds "before the start date" when {@code date} precedes it. */
    public void checkStart(LocalDate date, List<FieldError> errors) {
        LocalDate start = operations.current().startDate();
        if (start != null && date != null && date.isBefore(start)) {
            errors.add(FieldError.of("date", "transaction.beforeStart", DisplayFormats.date(start)));
        }
    }

    public TransactionCategoryEntity system(OrganizationEntity org, SystemCategory category) {
        return categories.findByOrganisationIdAndCode(org.getId(), category.code())
                .orElseThrow(() -> new IllegalStateException("System category missing: " + category.code()));
    }

    /** Records an entry after every check; returns the saved row. */
    @Transactional
    public FinancialTransactionEntity post(OrganizationEntity org, FinancialTransaction draft) {
        FinancialTransaction t = TransactionRules.normalize(draft).withRecording(clock.instant(), user());
        TransactionCategoryEntity categoryRow = t.categoryId() == null ? null
                : categories.findByIdAndOrganisationId(t.categoryId(), org.getId()).orElse(null);
        TransactionCategory category = categoryRow == null ? null : categoryRow.toDomain(org.currencyUnit());
        List<FieldError> errors = new ArrayList<>(TransactionRules.validate(t, category, today(org)));
        if (category != null && !category.active() && !t.isReversal()) {
            errors.add(FieldError.of("categoryId", "transaction.category.inactive", category.name()));
        }
        FinancialAccountEntity account = t.accountId() == null ? null
                : accounts.lock(org.getId(), t.accountId()).orElse(null);
        if (t.accountId() != null && account == null) {
            errors.add(FieldError.of("accountId", "transaction.account.unknown"));
        }
        if (account != null && t.date() != null && t.amount() != null && errors.isEmpty()) {
            checkAccount(org, account, t.date(), t.isReversal(), ownClosingDifference(org, t), errors);
            checkBalance(org, account, t.date(), t.signedMinor(), errors);
        }
        ValidationException.throwIfAny(errors);
        Instant now = clock.instant();
        FinancialTransactionEntity saved = transactions.saveAndFlush(
                new FinancialTransactionEntity(org.getId(), t.withNature(category.nature()), now));
        audit.created(AUDIT_TYPE, saved.getId(), snapshot(saved));
        listeners.orderedStream().forEach(l -> l.posted(org, saved));
        return saved;
    }

    /**
     * Reverses an entry: opposite entry dated {@code date} (in principle today), linked to the original. Triggers NO
     * module effect: the services of the modules call it and undo their own effects.
     */
    @Transactional
    public FinancialTransactionEntity reverse(OrganizationEntity org, long transactionId, String reason, LocalDate date) {
        FinancialTransactionEntity original = transactions.findByIdAndOrganisationId(transactionId, org.getId())
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "transaction.unknown")));
        if (original.getReversalOfId() != null) {
            throw ValidationException.of(FieldError.of(null, "transaction.reversal.ofReversal"));
        }
        if (original.getReversedById() != null) {
            throw ValidationException.of(FieldError.of(null, "transaction.reversal.already"));
        }
        if (date.isBefore(original.getDate())) {
            throw ValidationException.of(FieldError.of(null, "transaction.reversal.beforeOriginal"));
        }
        FinancialTransactionEntity reversal = post(org, TransactionRules.reversalOf(original.toDomain(org.currencyUnit()),
                date, clock.instant(), user(), reason));
        original.markReversed(reversal.getId(), clock.instant());
        transactions.saveAndFlush(original);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("reversalId", reversal.getId());
        details.put("date", date.toString());
        details.put("amount", original.getAmount());
        audit.updated(AUDIT_TYPE, original.getId(), snapshot(original), details, reason);
        listeners.orderedStream().forEach(l -> l.reversed(org, original, reversal));
        return reversal;
    }

    /**
     * Today's collection changed (the only exception to immutability, controlled by the collections service): amount,
     * account, vehicle, driver, label of its entry.
     */
    @Transactional
    public void amendCollection(OrganizationEntity org, FinancialTransactionEntity entry, FinancialTransaction after,
                                String reason) {
        List<FieldError> errors = new ArrayList<>();
        FinancialAccountEntity oldAccount = accounts.lock(org.getId(), entry.getAccountId()).orElseThrow();
        FinancialAccountEntity newAccount = entry.getAccountId().equals(after.accountId()) ? oldAccount
                : accounts.lock(org.getId(), after.accountId())
                .orElseThrow(() -> ValidationException.of(FieldError.of("accountId", "transaction.account.unknown")));
        checkAccount(org, newAccount, entry.getDate(), false, false, errors);
        checkAccount(org, oldAccount, entry.getDate(), true, false, errors);
        long before = entry.signed();
        long next = after.signedMinor();
        if (errors.isEmpty()) {
            if (oldAccount == newAccount) {
                checkBalance(org, newAccount, entry.getDate(), next - before, errors);
            } else {
                checkBalance(org, oldAccount, entry.getDate(), -before, errors);
                checkBalance(org, newAccount, entry.getDate(), next, errors);
            }
        }
        ValidationException.throwIfAny(errors);
        Map<String, Object> previous = snapshot(entry);
        entry.amendCollection(after, clock.instant());
        transactions.saveAndFlush(entry);
        audit.updated(AUDIT_TYPE, entry.getId(), previous, snapshot(entry), reason);
    }

    public long balance(OrganizationEntity org, FinancialAccountEntity account) {
        return account.getOpeningBalance() + transactions.signedTotal(org.getId(), account.getId());
    }

    /** End-of-day balance. */
    public long balanceAt(OrganizationEntity org, FinancialAccountEntity account, LocalDate day) {
        return account.getOpeningBalance() + transactions.signedTotalUpTo(org.getId(), account.getId(), day);
    }

    /** Current balance of every account of the organisation. */
    public Map<Long, Long> balances(OrganizationEntity org) {
        Map<Long, Long> totals = new HashMap<>();
        for (Object[] row : transactions.totalsByAccount(org.getId())) {
            totals.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        Map<Long, Long> result = new LinkedHashMap<>();
        for (FinancialAccountEntity a : accounts.findByOrganisationIdOrderByIdAsc(org.getId())) {
            result.put(a.getId(), a.getOpeningBalance() + totals.getOrDefault(a.getId(), 0L));
        }
        return result;
    }

    /** Last day locked by a closing, or null. */
    public LocalDate lockedThrough(OrganizationEntity org, long accountId) {
        return closings.findFirstByOrganisationIdAndAccountIdAndStatusOrderByDateDesc(org.getId(), accountId,
                ClosingStatus.CLOSED).map(CashClosingEntity::getDate).orElse(null);
    }

    /** The difference of a closing is dated the day it locks: the only entry allowed that day. */
    private boolean ownClosingDifference(OrganizationEntity org, FinancialTransaction t) {
        return t.source() == TransactionSource.CASH_CLOSING && !t.isReversal() && t.sourceId() != null
                && closings.findByIdAndOrganisationId(t.sourceId(), org.getId())
                .filter(c -> c.getStatus() == ClosingStatus.CLOSED && c.getAccountId().equals(t.accountId())
                        && c.getDate().equals(t.date())).isPresent();
    }

    private void checkAccount(OrganizationEntity org, FinancialAccountEntity account, LocalDate date,
                              boolean existingMovement, boolean closingOwn, List<FieldError> errors) {
        if (!account.isActive() && !existingMovement) {
            errors.add(FieldError.of("accountId", "transaction.account.inactive", account.getName()));
        }
        checkStart(date, errors);
        if (date.isBefore(account.getOpeningDate())) {
            errors.add(FieldError.of("date", "transaction.beforeOpening", account.getName(),
                    DisplayFormats.date(account.getOpeningDate())));
        }
        LocalDate locked = lockedThrough(org, account.getId());
        if (locked != null && !date.isAfter(locked) && !closingOwn) {
            errors.add(FieldError.of("date", "transaction.periodClosed", account.getName(), DisplayFormats.date(locked)));
        }
    }

    private void checkBalance(OrganizationEntity org, FinancialAccountEntity account, LocalDate from, long delta,
                              List<FieldError> errors) {
        if (delta >= 0 || account.isOverdraftAllowed()) {
            return;
        }
        long before = account.getOpeningBalance()
                + transactions.signedTotalUpTo(org.getId(), account.getId(), from.minusDays(1));
        List<long[]> days = transactions.dailyTotalsFrom(org.getId(), account.getId(), from).stream()
                .map(r -> new long[] {((Number) r[0]).longValue(), ((Number) r[1]).longValue()}).toList();
        long lowest = BalanceGuard.lowestFrom(before, from, days);
        FinancialAccount domain = account.toDomain(org.currencyUnit());
        if (!BalanceGuard.allows(lowest, delta, false)
                || !AccountRules.balanceAllowed(domain, Money.of(lowest + delta, org.currencyUnit()))) {
            errors.add(FieldError.of("amount", "account.insufficientBalance", account.getName(),
                    DisplayFormats.money(Math.max(lowest, 0), org.currencyUnit())));
        }
    }

    static Map<String, Object> snapshot(FinancialTransactionEntity t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("date", t.getDate().toString());
        m.put("direction", t.getDirection().name());
        m.put("categoryId", t.getCategoryId());
        m.put("nature", t.getNature().name());
        m.put("accountId", t.getAccountId());
        m.put("amount", t.getAmount());
        m.put("vehicleId", t.getVehicleId());
        m.put("driverId", t.getDriverId());
        m.put("label", t.getLabel());
        m.put("reference", t.getReference());
        m.put("source", t.getSource().name());
        m.put("sourceId", t.getSourceId());
        m.put("reversalOfId", t.getReversalOfId());
        m.put("reversedById", t.getReversedById());
        m.put("userName", t.getUserName());
        return m;
    }
}
