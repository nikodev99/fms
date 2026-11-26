package org.gu.fms.desktop.features.finance;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.gu.fms.desktop.features.collection.DailyPointService;
import org.gu.fms.desktop.features.settings.OperationsService;
import org.gu.fms.desktop.platform.audit.AuditAction;
import org.gu.fms.desktop.platform.audit.AuditLog;
import org.gu.fms.desktop.platform.db.TransactionManager;
import org.gu.fms.desktop.platform.format.Formats;
import org.gu.fms.desktop.platform.session.UserSession;
import org.gu.fms.domain.finance.ClosingPeriod;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.finance.*;
import org.gu.fms.domain.money.Money;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Clôture de caisse par compte et par période (instructions §4.5) — jour, semaine ou mois selon Paramètres :
 * <ul>
 *   <li>les périodes s'enchaînent sans trou depuis la date de démarrage (ou l'ouverture du compte si elle est
 *       postérieure) : on ne clôture une période que si la précédente l'est ;</li>
 *   <li>une période se clôture le jour où elle se termine ou après ; tous ses points journaliers doivent être
 *       validés ;</li>
 *   <li>solde théorique = solde de la veille du début + entrées − sorties ± virements ; écart = compté − théorique ;
 *       un écart est expliqué et passé en « Excédent / Manquant de caisse » au dernier jour de la période ;</li>
 *   <li>la clôture verrouille le compte jusqu'à la fin de la période ; seule la dernière se rouvre (motif), son écart
 *       est alors contre-passé à la même date.</li>
 * </ul>
 */
@Singleton
public final class ClosingService {

    static final String AUDIT_TYPE = "cash_closing";
    /** Au-delà, le retard est affiché « 365+ » : inutile de compter plus loin. */
    static final int LATE_CAP = 365;

    private final ClosingRepository closings;
    private final UserSession session;
    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final CategoryRepository categories;
    private final Ledger ledger;
    private final DailyPointService dailyPoints;
    private final TransactionManager tx;
    private final AuditLog audit;
    private final Clock clock;
    private final Formats formats;
    private final OperationsService operations;

    @Inject
    public ClosingService(ClosingRepository closings, AccountRepository accounts, TransactionRepository transactions,
                          CategoryRepository categories, Ledger ledger, DailyPointService dailyPoints,
                          TransactionManager tx, AuditLog audit, Clock clock, Formats formats, UserSession session,
                          OperationsService operations) {
        this.session = session;
        this.closings = closings;
        this.accounts = accounts;
        this.transactions = transactions;
        this.categories = categories;
        this.ledger = ledger;
        this.dailyPoints = dailyPoints;
        this.tx = tx;
        this.audit = audit;
        this.clock = clock;
        this.formats = formats;
        this.operations = operations;
    }

    /** Une ligne par compte actif : prochaine période, chiffres, dernière clôture, retard. */
    public List<ClosingRow> rows() {
        OperationsSettings ops = operations.load();
        LocalDate today = ledger.today();
        List<ClosingRow> rows = new ArrayList<>();
        for (FinancialAccount a : accounts.findAll()) {
            if (!a.active()) {
                continue;
            }
            CashClosing last = closings.latestClosed(a.id()).orElse(null);
            ClosingPeriod period = nextPeriod(a, ops, last);
            if (period == null) {
                rows.add(new ClosingRow(a, null, null, last, ClosingRow.State.NOT_STARTED, 0, null, null));
                continue;
            }
            LocalDate to = period.end().isAfter(today) ? today : period.end();
            ClosingFigures figures = to.isBefore(period.start()) ? null
                    : transactions.figures(a.id(), period.start(), to, a.openingBalance());
            ClosingRow.State state = period.closableOn(today) ? ClosingRow.State.DUE : ClosingRow.State.RUNNING;
            rows.add(new ClosingRow(a, period, figures, last, state, late(period, ops, today), null, null));
        }
        return rows;
    }

    /** Prochaine période à clôturer pour un compte ; null tant que la date de démarrage n'est pas choisie. */
    public ClosingPeriod nextPeriod(FinancialAccount account) {
        return nextPeriod(account, operations.load(), closings.latestClosed(account.id()).orElse(null));
    }

    private static ClosingPeriod nextPeriod(FinancialAccount a, OperationsSettings ops, CashClosing last) {
        if (!ops.started()) {
            return null;
        }
        LocalDate start = a.openingDate() != null && a.openingDate().isAfter(ops.startDate()) ? a.openingDate()
                : ops.startDate();
        return ClosingPeriod.next(start, last == null ? null : last.date(), ops.frequency());
    }

    /** Périodes terminées avant aujourd'hui et pas encore clôturées. */
    private static int late(ClosingPeriod next, OperationsSettings ops, LocalDate today) {
        int count = 0;
        ClosingPeriod p = next;
        while (p.end().isBefore(today) && count < LATE_CAP) {
            count++;
            p = ClosingPeriod.next(p.start(), p.end(), ops.frequency());
        }
        return count;
    }

    /**
     * Clôture la prochaine période du compte. {@code periodEnd} doit être la fin de cette période (protection contre
     * une saisie faite sur des chiffres périmés).
     */
    public CashClosing close(long accountId, LocalDate periodEnd, Money actual, String explanationInput) {
        return tx.inTransaction(c -> {
            FinancialAccount account = accounts.findById(accountId)
                    .orElseThrow(() -> ValidationException.of(FieldError.of(null, "transaction.account.unknown")));
            ClosingPeriod period = nextPeriod(account);
            if (period == null) {
                throw ValidationException.of(FieldError.of(null, "closing.noStartDate"));
            }
            if (periodEnd == null || !periodEnd.equals(period.end())) {
                throw ValidationException.of(FieldError.of(null, "closing.notNextPeriod", account.name(),
                        formats.date(period.start()), formats.date(period.end())));
            }
            LocalDate today = ledger.today();
            if (!period.closableOn(today)) {
                throw ValidationException.of(FieldError.of(null, "closing.periodNotOver", formats.date(period.end())));
            }
            String explanation = TextRules.normalize(explanationInput);
            ClosingFigures figures = transactions.figures(accountId, period.start(), period.end(),
                    account.openingBalance());
            List<FieldError> errors = new ArrayList<>(ClosingRules.validate(period.end(), today, account, figures,
                    actual, explanation));
            ValidationException.throwIfAny(errors);
            for (LocalDate d = period.start(); !d.isAfter(period.end()); d = d.plusDays(1)) {
                long pending = dailyPoints.pendingCount(d);
                if (pending > 0) {
                    throw ValidationException.of(FieldError.of(null, "closing.dailyPointPending", pending,
                            formats.date(d)));
                }
            }
            Money difference = actual.minus(figures.expected());
            CashClosing draft = new CashClosing(null, 0, accountId, period.start(), period.end(), figures.opening(),
                    figures.inflows(), figures.outflows(), figures.transfersIn(), figures.transfersOut(),
                    figures.expected(), actual, difference, explanation, null, ledger.user(), clock.instant(),
                    ClosingStatus.CLOSED, null, null);
            long id = closings.insert(draft);
            CashClosing saved = draft.withIdentity(id, 0);
            if (!difference.isZero()) {
                boolean surplus = difference.isPositive();
                FinancialTransaction posted = ledger.post(new FinancialTransaction(null, 0, period.end(), null,
                        surplus ? TransactionDirection.INFLOW : TransactionDirection.OUTFLOW,
                        categories.system(surplus ? SystemCategory.CASH_SURPLUS : SystemCategory.CASH_SHORTAGE).id(),
                        null, accountId, surplus ? difference : difference.negate(), null, null,
                        "Écart de clôture — " + explanation, null, TransactionSource.CASH_CLOSING, id, null, null, null));
                closings.linkDifference(id, posted.id());
                saved = closings.findById(id).orElseThrow();
            }
            audit.event(AUDIT_TYPE, id, AuditAction.CLOSE, closings.snapshot(saved), explanation);
            return saved;
        });
    }

    /** Rouvre la DERNIÈRE clôture d'un compte ; son écart éventuel est contre-passé à la date clôturée. */
    public CashClosing reopen(long closingId, String reason) {
        session.requireOwner();
        return tx.inTransaction(c -> {
            CashClosing closing = closings.findById(closingId)
                    .orElseThrow(() -> ValidationException.of(FieldError.of(null, "closing.unknown")));
            String text = TextRules.normalize(reason);
            if (text == null) {
                throw ValidationException.of(FieldError.of("reason", "closing.reopenReasonRequired"));
            }
            if (closing.status() != ClosingStatus.CLOSED) {
                throw ValidationException.of(FieldError.of(null, "closing.notClosed"));
            }
            if (!closing.date().equals(closings.lockedThrough(closing.accountId()))) {
                throw ValidationException.of(FieldError.of(null, "closing.notLatest"));
            }
            CashClosing reopened = closing.reopened(text, clock.instant());
            long version = closings.update(reopened);
            if (closing.differenceTransactionId() != null) {
                ledger.reverse(closing.differenceTransactionId(), text, closing.date());
            }
            audit.event(AUDIT_TYPE, closing.id(), AuditAction.REOPEN, Map.of("date", closing.date()), text);
            return reopened.withIdentity(closing.id(), version);
        });
    }
}