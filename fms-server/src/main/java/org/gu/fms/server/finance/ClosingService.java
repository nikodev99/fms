package org.gu.fms.server.finance;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.finance.*;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.server.collection.DailyPointService;
import org.gu.fms.server.finance.api.CloseRequest;
import org.gu.fms.server.finance.api.ClosingRowView;
import org.gu.fms.server.finance.api.ClosingView;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.crud.DisplayFormats;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.settings.ModuleArea;
import org.gu.fms.server.settings.OperationsSettingsService;
import org.gu.fms.server.settings.SettingsAccess;
import org.springframework.stereotype.Service;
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
 * Cash closing per account and per period (desktop ClosingService, instructions §4.5), day, week or month:
 * <ul>
 *   <li>periods follow each other without a gap from the start date (or the account's opening if later): a period is
 *       closed only when the previous one is;</li>
 *   <li>a period is closed the day it ends or later; all its daily points must be validated;</li>
 *   <li>expected = balance of the day before + inflows - outflows ± transfers; difference = counted - expected; a
 *       difference is explained and recorded as "Cash surplus / shortage" on the last day of the period;</li>
 *   <li>the closing locks the account up to the end of the period; only the last one is reopened (owner, reason),
 *       its difference reversed on the same date.</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class ClosingService {

    static final String AUDIT_TYPE = "cash_closing";

    private final CashClosingRepository closings;
    private final CashCountLineRepository countLines;
    private final FinancialAccountRepository accounts;
    private final FinancialTransactionRepository transactions;
    private final Ledger ledger;
    private final DailyPointService dailyPoints;
    private final OperationsSettingsService operations;
    private final OrganizationService organisations;
    private final SettingsAccess access;
    private final AuditLog audit;
    private final Clock clock;

    public ClosingService(CashClosingRepository closings, CashCountLineRepository countLines,
                          FinancialAccountRepository accounts, FinancialTransactionRepository transactions, Ledger ledger,
                          DailyPointService dailyPoints, OperationsSettingsService operations, OrganizationService organisations,
                          SettingsAccess access, AuditLog audit, Clock clock) {
        this.countLines = countLines;
        this.closings = closings;
        this.accounts = accounts;
        this.transactions = transactions;
        this.ledger = ledger;
        this.dailyPoints = dailyPoints;
        this.operations = operations;
        this.organisations = organisations;
        this.access = access;
        this.audit = audit;
        this.clock = clock;
    }

    /** A row per active account: next period, its figures, last closing, delay. */
    public List<ClosingRowView> rows() {
        OrganizationEntity org = organisations.current();
        OperationsSettings ops = operations.current();
        LocalDate today = organisations.today(org);
        Map<String, Integer> pendingCache = new HashMap<>();
        List<ClosingRowView> rows = new ArrayList<>();
        for (FinancialAccountEntity a : accounts.findByOrganisationIdOrderByIdAsc(org.getId())) {
            if (!a.isActive()) {
                continue;
            }
            CashClosingEntity last = latest(org, a.getId());
            ClosingView lastView = last == null ? null : view(last, a.getName(), true, org);
            boolean countable = countable(org, a);
            boolean countRequired = countable && last != null && lastView.count().isEmpty();
            List<ClosingRowView.Denomination> denominations = countable ? denominations(org) : List.of();
            ClosingPeriod period = ClosingSchedule.next(a.getOpeningDate(), ops, last == null ? null : last.getDate());
            if (period == null) {
                rows.add(new ClosingRowView(a.getId(), a.getName(), a.getType().name(), "NOT_STARTED", null, null, null,
                        null, null, null, null, null, null, 0, 0, lastView, countable, countRequired, denominations,
                        org.getCurrency()));
                continue;
            }
            LocalDate to = period.end().isAfter(today) ? today : period.end();
            ClosingFigures f = to.isBefore(period.start()) ? null : figures(org, a, period.start(), to);
            int pending = to.isBefore(period.start()) ? 0 : pendingCache.computeIfAbsent(period.start() + "/" + to,
                    _ -> dailyPoints.pendingByDay(org, period.start(), to).values().stream()
                            .mapToInt(Integer::intValue).sum());
            rows.add(new ClosingRowView(a.getId(), a.getName(), a.getType().name(),
                    period.closableOn(today) ? "DUE" : "RUNNING", period.start(), period.end(), to,
                    f == null ? null : f.opening().minor(), f == null ? null : f.inflows().minor(),
                    f == null ? null : f.outflows().minor(), f == null ? null : f.transfersIn().minor(),
                    f == null ? null : f.transfersOut().minor(), f == null ? null : f.expected().minor(),
                    ClosingSchedule.late(period, ops, today), pending, lastView, countable, countRequired,
                    denominations, org.getCurrency()));
        }
        return rows;
    }

    /** Closings of an account (or of every account), newest first. */
    public List<ClosingView> history(Long accountId) {
        OrganizationEntity org = organisations.current();
        Map<Long, String> names = new LinkedHashMap<>();
        Map<Long, Long> latest = new HashMap<>();
        for (FinancialAccountEntity a : accounts.findByOrganisationIdOrderByIdAsc(org.getId())) {
            names.put(a.getId(), a.getName());
            CashClosingEntity last = latest(org, a.getId());
            if (last != null) {
                latest.put(a.getId(), last.getId());
            }
        }
        List<CashClosingEntity> list = accountId == null
                ? closings.findTop50ByOrganisationIdOrderByClosedAtDesc(org.getId())
                : closings.findByOrganisationIdAndAccountIdOrderByDateDescIdDesc(org.getId(), accountId);
        return list.stream()
                .map(c -> view(c, names.getOrDefault(c.getAccountId(), "?"),
                        c.getId().equals(latest.get(c.getAccountId())), org))
                .toList();
    }

    /** Overdue periods per active account (alerts): account id → [delay, first day of the next period]. */
    public Map<Long, ClosingDelay> delays(OrganizationEntity org) {
        OperationsSettings ops = operations.current();
        LocalDate today = organisations.today(org);
        Map<Long, ClosingDelay> result = new LinkedHashMap<>();
        for (FinancialAccountEntity a : accounts.findByOrganisationIdOrderByIdAsc(org.getId())) {
            if (!a.isActive()) {
                continue;
            }
            CashClosingEntity last = latest(org, a.getId());
            ClosingPeriod period = ClosingSchedule.next(a.getOpeningDate(), ops, last == null ? null : last.getDate());
            if (period != null) {
                int late = ClosingSchedule.late(period, ops, today);
                if (late > 0) {
                    result.put(a.getId(), new ClosingDelay(a.getName(), late, period.start()));
                }
            }
        }
        return result;
    }

    public record ClosingDelay(String accountName, int late, LocalDate since) {
    }

    /** Closes the next period of the account. */
    @Transactional
    public ClosingView close(CloseRequest r) {
        access.requireEdit(ModuleArea.CASH);
        OrganizationEntity org = organisations.current();
        CurrencyUnit currency = org.currencyUnit();
        if (r.accountId() == null) {
            throw ValidationException.of(FieldError.of("accountId", "validation.required"));
        }
        // the account row is locked: no entry can be posted on it while it is being closed
        FinancialAccountEntity account = accounts.lock(org.getId(), r.accountId())
                .orElseThrow(() -> ValidationException.of(FieldError.of("accountId", "transaction.account.unknown")));
        OperationsSettings ops = operations.current();
        CashClosingEntity last = latest(org, account.getId());
        ClosingPeriod period = ClosingSchedule.next(account.getOpeningDate(), ops, last == null ? null : last.getDate());
        if (period == null) {
            throw ValidationException.of(FieldError.of(null, "closing.noStartDate"));
        }
        if (r.periodEnd() == null || !r.periodEnd().equals(period.end())) {
            throw ValidationException.of(FieldError.of(null, "closing.notNextPeriod", account.getName(),
                    DisplayFormats.date(period.start()), DisplayFormats.date(period.end())));
        }
        LocalDate today = organisations.today(org);
        if (!period.closableOn(today)) {
            throw ValidationException.of(FieldError.of(null, "closing.periodNotOver", DisplayFormats.date(period.end())));
        }
        String explanation = TextRules.normalize(r.explanation());
        Money actual = Inputs.money(r.actual(), currency);
        ClosingFigures figures = figures(org, account, period.start(), period.end());
        List<CashCountLine> count = count(r);
        boolean countable = countable(org, account);
        boolean previousUncounted = countable && last != null && !countLines.existsByClosingId(last.getId());
        List<FieldError> errors = new ArrayList<>(ClosingRules.validate(period.end(), today,
                account.toDomain(currency), figures, actual, explanation));
        errors.addAll(CashCountRules.validate(count, countable, previousUncounted, org.getCurrency(), actual));
        ValidationException.throwIfAny(errors);
        Map<LocalDate, Integer> pending = dailyPoints.pendingByDay(org, period.start(), period.end());
        if (!pending.isEmpty()) {
            Map.Entry<LocalDate, Integer> first = pending.entrySet().iterator().next();
            throw ValidationException.of(FieldError.of(null, "closing.dailyPointPending", first.getValue(),
                    DisplayFormats.date(first.getKey())));
        }
        Money difference = actual.minus(figures.expected());
        Instant now = clock.instant();
        CashClosing draft = new CashClosing(null, 0, account.getId(), period.start(), period.end(), figures.opening(),
                figures.inflows(), figures.outflows(), figures.transfersIn(), figures.transfersOut(),
                figures.expected(), actual, difference, explanation, null, ledger.user(), now, ClosingStatus.CLOSED,
                null, null);
        CashClosingEntity saved = closings.saveAndFlush(new CashClosingEntity(org.getId(), draft, now));
        long closingId = saved.getId();
        countLines.saveAllAndFlush(count.stream().map(l -> new CashCountLineEntity(org.getId(), closingId, l)).toList());
        if (!difference.isZero()) {
            boolean surplus = difference.isPositive();
            FinancialTransactionEntity posted = ledger.post(org, new FinancialTransaction(null, 0, period.end(), null,
                    surplus ? TransactionDirection.INFLOW : TransactionDirection.OUTFLOW,
                    ledger.system(org, surplus ? SystemCategory.CASH_SURPLUS : SystemCategory.CASH_SHORTAGE).getId(),
                    null, account.getId(), surplus ? difference : difference.negate(), null, null,
                    "Écart de clôture — " + explanation, null, TransactionSource.CASH_CLOSING, saved.getId(), null,
                    null, null));
            saved.linkDifference(posted.getId(), now);
            saved = closings.saveAndFlush(saved);
        }
        ClosingView view = view(saved, account.getName(), true, org);
        audit.created(AUDIT_TYPE, saved.getId(), view);
        return view;
    }

    /** Reopens the LAST closing of an account (owner); its difference is reversed on the closed date. */
    @Transactional
    public ClosingView reopen(long id, String reasonInput) {
        access.requireEdit(ModuleArea.TREASURY_CONTROL);
        OrganizationEntity org = organisations.current();
        CashClosingEntity closing = closings.findByIdAndOrganisationId(id, org.getId())
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "closing.unknown")));
        FinancialAccountEntity account = accounts.lock(org.getId(), closing.getAccountId()).orElseThrow();
        String reason = TextRules.normalize(reasonInput);
        if (reason == null) {
            throw ValidationException.of(FieldError.of("reason", "closing.reopenReasonRequired"));
        }
        if (reason.length() > ClosingRules.EXPLANATION_MAX) {
            throw ValidationException.of(FieldError.of("reason", "validation.maxLength", ClosingRules.EXPLANATION_MAX));
        }
        if (closing.getStatus() != ClosingStatus.CLOSED) {
            throw ValidationException.of(FieldError.of(null, "closing.notClosed"));
        }
        CashClosingEntity last = latest(org, closing.getAccountId());
        if (last == null || !last.getId().equals(closing.getId())) {
            throw ValidationException.of(FieldError.of(null, "closing.notLatest"));
        }
        ClosingView before = view(closing, account.getName(), true, org);
        closing.reopen(reason, clock.instant());
        closing = closings.saveAndFlush(closing);
        if (closing.getDifferenceTransactionId() != null) {
            ledger.reverse(org, closing.getDifferenceTransactionId(), reason, closing.getDate());
        }
        ClosingView after = view(closing, account.getName(), false, org);
        audit.updated(AUDIT_TYPE, closing.getId(), before, after, reason);
        return after;
    }

    private CashClosingEntity latest(OrganizationEntity org, long accountId) {
        return closings.findFirstByOrganisationIdAndAccountIdAndStatusOrderByDateDesc(org.getId(), accountId,
                ClosingStatus.CLOSED).orElse(null);
    }

    private ClosingFigures figures(OrganizationEntity org, FinancialAccountEntity a, LocalDate from, LocalDate to) {
        CurrencyUnit currency = org.currencyUnit();
        long before = a.getOpeningBalance() + transactions.signedTotalUpTo(org.getId(), a.getId(), from.minusDays(1));
        Object[] sums = transactions.figures(org.getId(), a.getId(), from, to).getFirst();
        return new ClosingFigures(Money.of(before, currency), Money.of(n(sums[0]), currency),
                Money.of(n(sums[1]), currency), Money.of(n(sums[2]), currency), Money.of(n(sums[3]), currency));
    }

    private static long n(Object value) {
        return value == null ? 0 : ((Number) value).longValue();
    }

    private ClosingView view(CashClosingEntity entity, String accountName, boolean latest, OrganizationEntity org) {
        CashClosing c = entity.toDomain(org.currencyUnit());
        List<ClosingView.CountView> count = countLines.findByClosingIdInOrderByClosingIdAscIdAsc(List.of(entity.getId()))
                .stream().map(CashCountLineEntity::toDomain)
                .map(l -> new ClosingView.CountView(l.kind().name(), l.value(), l.quantity(), l.amount())).toList();
        return new ClosingView(entity.getId(), c.accountId(), accountName, c.periodStart(), c.date(),
                c.openingBalance().minor(), c.inflows().minor(), c.outflows().minor(), c.transfersIn().minor(),
                c.transfersOut().minor(), c.expected().minor(), c.actual().minor(), c.difference().minor(),
                c.explanation(), c.cashier(), c.closedAt(), c.status(), c.reopenReason(), c.reopenedAt(),
                latest && c.status() == ClosingStatus.CLOSED, count, org.getCurrency());
    }

    /** A cash account whose currency has a known range of notes and coins. */
    private static boolean countable(OrganizationEntity org, FinancialAccountEntity a) {
        return a.getType() == AccountType.CASH && !CashCountRules.denominations(org.getCurrency()).isEmpty();
    }

    private static List<ClosingRowView.Denomination> denominations(OrganizationEntity org) {
        return CashCountRules.denominations(org.getCurrency()).stream()
                .map(d -> new ClosingRowView.Denomination(d.kind().name(), d.value())).toList();
    }

    /** Lines with a quantity; an unknown kind or a missing value is refused by the rules. */
    static List<CashCountLine> count(CloseRequest r) {
        if (r.count() == null) {
            return List.of();
        }
        List<CashCountLine> lines = new ArrayList<>();
        for (CloseRequest.CountLine l : r.count()) {
            if (l == null || l.quantity() == null || l.quantity() == 0) {
                continue;
            }
            CashDenomination.Kind kind;
            try {
                kind = CashDenomination.Kind.valueOf(String.valueOf(l.kind()));
            } catch (IllegalArgumentException e) {
                throw ValidationException.of(FieldError.of("count", "closing.count.unknownDenomination", l.value()));
            }
            lines.add(new CashCountLine(kind, l.value() == null ? 0 : l.value(), l.quantity()));
        }
        return lines;
    }
}
