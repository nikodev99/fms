package org.gu.fms.desktop.features.payroll;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.gu.fms.desktop.features.collection.DriverLedgerService;
import org.gu.fms.desktop.features.driver.DriverRepository;
import org.gu.fms.desktop.features.finance.CategoryRepository;
import org.gu.fms.desktop.features.finance.Ledger;
import org.gu.fms.desktop.features.finance.ReversalHandler;
import org.gu.fms.desktop.platform.audit.AuditAction;
import org.gu.fms.desktop.platform.audit.AuditLog;
import org.gu.fms.desktop.platform.db.TransactionManager;
import org.gu.fms.desktop.platform.format.Formats;
import org.gu.fms.desktop.platform.session.UserSession;
import org.gu.fms.desktop.platform.settings.AppSettings;
import org.gu.fms.domain.collection.LedgerRubric;
import org.gu.fms.domain.collection.LedgerSource;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.driver.DepositKind;
import org.gu.fms.domain.driver.DepositMovement;
import org.gu.fms.domain.driver.DepositRules;
import org.gu.fms.domain.driver.Driver;
import org.gu.fms.domain.finance.FinancialTransaction;
import org.gu.fms.domain.finance.SystemCategory;
import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.domain.finance.TransactionSource;
import org.gu.fms.domain.money.Money;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Cautions des chauffeurs (instructions §4.2 et §4.7). La caution reçue est une dette envers le chauffeur, jamais
 * une recette : entrée de trésorerie de nature « compte chauffeur », hors résultat. Elle se restitue (sortie de
 * trésorerie) ou s'impute sur une dette du chauffeur, sur approbation du propriétaire et sans trésorerie.
 */
@Singleton
public final class DepositService implements ReversalHandler {

    static final String AUDIT_TYPE = "driver_deposit";

    private final DepositRepository deposits;
    private final Ledger ledger;
    private final CategoryRepository categories;
    private final DriverRepository drivers;
    private final DriverLedgerService driverLedger;
    private final TransactionManager tx;
    private final AuditLog audit;
    private final UserSession session;
    private final Clock clock;
    private final Formats formats;
    private final AppSettings settings;

    @Inject
    public DepositService(DepositRepository deposits, Ledger ledger, CategoryRepository categories,
                          DriverRepository drivers, DriverLedgerService driverLedger, TransactionManager tx,
                          AuditLog audit, UserSession session, Clock clock, Formats formats,
                          AppSettings settings) {
        this.deposits = deposits;
        this.ledger = ledger;
        this.categories = categories;
        this.drivers = drivers;
        this.driverLedger = driverLedger;
        this.tx = tx;
        this.audit = audit;
        this.session = session;
        this.clock = clock;
        this.formats = formats;
        this.settings = settings;
    }

    public List<DepositMovement> movements() {
        return deposits.findAll();
    }

    public List<DepositMovement> movements(long driverId) {
        return deposits.findForDriver(driverId);
    }

    public Money held(long driverId) {
        return deposits.held(driverId);
    }

    public Map<Long, Money> heldByDriver() {
        return deposits.heldByDriver();
    }

    /** Caution reçue : entrée de trésorerie sur le compte choisi. */
    public DepositMovement receive(Long driverId, Long accountId, LocalDate date, Money amount, String label) {
        return tx.inTransaction(c -> {
            Driver d = driver(driverId);
            FinancialTransaction t = ledger.post(transaction(TransactionDirection.INFLOW,
                    SystemCategory.DEPOSIT_RECEIVED, d, accountId, date, amount, label, "Caution reçue — "));
            return insert(d.id(), t.date(), DepositKind.RECEIVED, t.amount().minor(), t.id(), null, null, null,
                    t.label());
        });
    }

    /** Caution restituée : sortie de trésorerie, au plus la caution détenue. */
    public DepositMovement giveBack(Long driverId, Long accountId, LocalDate date, Money amount, String label) {
        return tx.inTransaction(c -> {
            Driver d = driver(driverId);
            ValidationException.throwIfAny(DepositRules.checkWithdrawal(amount, deposits.held(d.id())));
            FinancialTransaction t = ledger.post(transaction(TransactionDirection.OUTFLOW,
                    SystemCategory.DEPOSIT_RETURNED, d, accountId, date, amount, label, "Caution restituée — "));
            return insert(d.id(), t.date(), DepositKind.RETURNED, -t.amount().minor(), t.id(), null, null, null,
                    t.label());
        });
    }

    /**
     * Imputation sur une dette du chauffeur (propriétaire seulement) : la caution diminue et la dette de la rubrique
     * choisie aussi, sans mouvement de trésorerie (l'argent est déjà en caisse depuis la réception).
     */
    public DepositMovement apply(Long driverId, LedgerRubric rubric, LocalDate date, Money amount, String label) {
        session.requireOwner();
        List<FieldError> errors = new ArrayList<>();
        TextRules.required(errors, "rubric", rubric);
        TextRules.required(errors, "date", date);
        String text = TextRules.normalize(label);
        TextRules.requireText(errors, "label", text, 200);
        if (date != null) {
            if (date.isAfter(ledger.today())) {
                errors.add(FieldError.of("date", "validation.notInFuture"));
            }
            ledger.checkStart(date, errors);
        }
        ValidationException.throwIfAny(errors);
        return tx.inTransaction(c -> {
            Driver d = driver(driverId);
            Money debt = driverLedger.balance(d.id()).of(rubric);
            ValidationException.throwIfAny(DepositRules.checkApplication(amount, deposits.held(d.id()),
                    debt.isPositive() ? debt : Money.zero(amount.currency())));
            DepositMovement m = insert(d.id(), date, DepositKind.APPLIED, -amount.minor(), null, rubric, null, null,
                    text);
            driverLedger.post(d.id(), date, rubric, -amount.minor(), LedgerSource.DEPOSIT, m.id(), text);
            return m;
        });
    }

    /** Annule une imputation (propriétaire) : la caution et la dette reviennent, à la date du jour. */
    public DepositMovement cancelApplication(long movementId, String reason) {
        session.requireOwner();
        String text = requireReason(reason);
        return tx.inTransaction(c -> {
            DepositMovement m = deposits.findById(movementId)
                    .orElseThrow(() -> ValidationException.of(FieldError.of(null, "deposit.unknown")));
            if (m.kind() != DepositKind.APPLIED || m.isReversal() || deposits.isReversed(m.id())) {
                throw ValidationException.of(FieldError.of(null, "deposit.notCancellable"));
            }
            LocalDate today = ledger.today();
            DepositMovement back = insert(m.driverId(), today, DepositKind.APPLIED, -m.amount().minor(), null,
                    m.appliedTo(), null, m.id(), "Annulation : " + text);
            driverLedger.post(m.driverId(), today, m.appliedTo(), -m.amount().minor(), LedgerSource.DEPOSIT, back.id(),
                    "Annulation : " + text);
            audit.event(AUDIT_TYPE, m.id(), AuditAction.CANCEL, Map.of("amount", m.amount().minor()), text);
            return back;
        });
    }

    // ---- Reprises d'ouverture (appelées par OpeningService, dans sa transaction) ------------------------------------

    public DepositMovement opening(long driverId, LocalDate start, Money amount, long openingId, String label) {
        return insert(driverId, start, DepositKind.OPENING, amount.minor(), null, null, openingId, null, label);
    }

    public void cancelOpening(long openingId, String reason) {
        DepositMovement m = deposits.findByOpening(openingId)
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "deposit.unknown")));
        if (deposits.held(m.driverId()).compareTo(m.amount()) < 0) {
            throw ValidationException.of(FieldError.of(null, "opening.depositUsed",
                    formats.money(deposits.held(m.driverId()))));
        }
        insert(m.driverId(), m.date(), DepositKind.OPENING, -m.amount().minor(), null, null, openingId, m.id(),
                "Annulation : " + reason);
    }

    // ---- Contre-passation depuis l'écran Transactions -------------------------------------------------

    @Override
    public Set<TransactionSource> sources() {
        return Set.of(TransactionSource.DEPOSIT);
    }

    /** La réception (ou la restitution) annulée quitte aussi la caution du chauffeur. */
    @Override
    public FinancialTransaction reverse(FinancialTransaction original, String reason) {
        DepositMovement m = deposits.findByTransaction(original.id())
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "deposit.unknown")));
        if (m.amount().isPositive() && deposits.held(m.driverId()).compareTo(m.amount()) < 0) {
            throw ValidationException.of(FieldError.of(null, "deposit.reverseAboveHeld",
                    formats.money(deposits.held(m.driverId()))));
        }
        FinancialTransaction reversal = ledger.reverse(original.id(), reason, ledger.today());
        insert(m.driverId(), reversal.date(), m.kind(), -m.amount().minor(), reversal.id(), null, null, m.id(),
                "Annulation : " + reason);
        return reversal;
    }

    private DepositMovement insert(long driverId, LocalDate date, DepositKind kind, long signedMinor, Long transactionId,
                                   LedgerRubric appliedTo, Long openingId, Long reversalOf, String label) {
        DepositMovement m = new DepositMovement(null, 0, driverId, date, clock.instant(), kind,
                Money.of(signedMinor, settings.currency()), transactionId, appliedTo, openingId, reversalOf, label,
                session.currentUser().displayName());
        long id = deposits.insert(m);
        DepositMovement saved = m.withIdentity(id, 0);
        Map<String, Object> snapshot = new LinkedHashMap<>(deposits.snapshot(saved));
        audit.created(AUDIT_TYPE, id, snapshot);
        return saved;
    }

    private Driver driver(Long driverId) {
        if (driverId == null) {
            throw ValidationException.of(FieldError.of("driverId", "validation.required"));
        }
        return drivers.findById(driverId)
                .orElseThrow(() -> ValidationException.of(FieldError.of("driverId", "collection.driver.unknown")));
    }

    private static String requireReason(String reason) {
        String text = TextRules.normalize(reason);
        if (text == null) {
            throw ValidationException.of(FieldError.of("reason", "transaction.reversal.reasonRequired"));
        }
        return text;
    }

    private FinancialTransaction transaction(TransactionDirection direction, SystemCategory category, Driver d,
                                             Long accountId, LocalDate date, Money amount, String label, String prefix) {
        String text = TextRules.normalizeSpaces(label);
        return new FinancialTransaction(null, 0, date, null, direction, categories.system(category).id(), null,
                accountId, amount, null, d.id(), text == null ? prefix + d.displayName() : text, null,
                TransactionSource.DEPOSIT, d.id(), null, null, null);
    }
}
