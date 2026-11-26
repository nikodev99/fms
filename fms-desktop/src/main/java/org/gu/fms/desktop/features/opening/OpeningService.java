package org.gu.fms.desktop.features.opening;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.gu.fms.desktop.features.collection.DriverLedgerService;
import org.gu.fms.desktop.features.driver.DriverRepository;
import org.gu.fms.desktop.features.payroll.DepositService;
import org.gu.fms.desktop.features.settings.OperationsService;
import org.gu.fms.desktop.features.vehicle.VehicleRepository;
import org.gu.fms.desktop.platform.audit.AuditAction;
import org.gu.fms.desktop.platform.audit.AuditLog;
import org.gu.fms.desktop.platform.db.TransactionManager;
import org.gu.fms.desktop.platform.format.Formats;
import org.gu.fms.desktop.platform.services.CrudService;
import org.gu.fms.desktop.platform.session.UserSession;
import org.gu.fms.domain.collection.LedgerSource;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.money.Money;
import org.gu.fms.domain.opening.OpeningEntry;
import org.gu.fms.domain.opening.OpeningKind;
import org.gu.fms.domain.opening.OpeningRules;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Paramètres › Reprises d'ouverture (propriétaire seulement) : ce qui existait à la date de démarrage et que FMS ne
 * peut pas déduire. Aucune transaction de trésorerie : l'argent a circulé avant le démarrage et figure déjà dans les
 * soldes d'ouverture des comptes.
 * <ul>
 *   <li>Manquants, autres dettes, avances sur salaire → compte du chauffeur (retenus ensuite en paie) ;</li>
 *   <li>Caution → caution détenue du chauffeur (restituable, imputable) ;</li>
 *   <li>Réparations → cumul du véhicule pour son seuil de réparation.</li>
 * </ul>
 * Une reprise erronée s'annule (motif) ; si son montant a déjà été retenu, restitué ou imputé, l'annulation est
 * refusée : il faut alors corriger par un ajustement daté.
 */
@Singleton
public final class OpeningService implements CrudService<OpeningEntry> {

    static final String AUDIT_TYPE = "opening_entry";

    private final OpeningRepository openings;
    private final DriverRepository drivers;
    private final VehicleRepository vehicles;
    private final DriverLedgerService driverLedger;
    private final DepositService deposits;
    private final OperationsService operations;
    private final TransactionManager tx;
    private final AuditLog audit;
    private final UserSession session;
    private final Clock clock;
    private final Formats formats;

    @Inject
    public OpeningService(OpeningRepository openings, DriverRepository drivers, VehicleRepository vehicles,
                          DriverLedgerService driverLedger, DepositService deposits, OperationsService operations,
                          TransactionManager tx, AuditLog audit, UserSession session, Clock clock, Formats formats) {
        this.openings = openings;
        this.drivers = drivers;
        this.vehicles = vehicles;
        this.driverLedger = driverLedger;
        this.deposits = deposits;
        this.operations = operations;
        this.tx = tx;
        this.audit = audit;
        this.session = session;
        this.clock = clock;
        this.formats = formats;
    }

    @Override
    public List<OpeningEntry> findAll() {
        return openings.findAll();
    }

    public Map<Long, Money> repairsByVehicle() {
        return openings.repairsByVehicle();
    }

    /** Date de démarrage (date de toutes les reprises), ou null si elle n'est pas choisie. */
    public LocalDate startDate() {
        return operations.load().startDate();
    }

    @Override
    public OpeningEntry save(OpeningEntry input) {
        if (!input.isNew()) {
            throw ValidationException.of(FieldError.of(null, "opening.readOnly"));
        }
        session.requireOwner();
        LocalDate start = startDate();
        if (start == null) {
            throw ValidationException.of(FieldError.of(null, "opening.noStartDate"));
        }
        List<FieldError> errors = new ArrayList<>(OpeningRules.validate(input));
        return tx.inTransaction(c -> {
            if (input.kind() != null && input.kind().forDriver() && input.driverId() != null
                    && drivers.findById(input.driverId()).isEmpty()) {
                errors.add(FieldError.of("driverId", "collection.driver.unknown"));
            }
            if (input.kind() == OpeningKind.REPAIRS && input.vehicleId() != null
                    && vehicles.findById(input.vehicleId()).isEmpty()) {
                errors.add(FieldError.of("vehicleId", "opening.vehicleUnknown"));
            }
            ValidationException.throwIfAny(errors);
            OpeningEntry ready = input.recorded(start, TextRules.normalize(input.label()),
                    session.currentUser().displayName(), clock.instant());
            long id = openings.insert(ready);
            OpeningEntry saved = ready.withIdentity(id, 0);
            if (saved.kind().rubric() != null) {
                driverLedger.post(saved.driverId(), start, saved.kind().rubric(), saved.amount().minor(),
                        LedgerSource.OPENING, id, "Reprise d'ouverture — " + saved.label());
            } else if (saved.kind() == OpeningKind.DEPOSIT) {
                deposits.opening(saved.driverId(), start, saved.amount(), id, "Reprise d'ouverture — " + saved.label());
            }
            audit.created(AUDIT_TYPE, id, openings.snapshot(saved));
            return saved;
        });
    }

    /**
     * Annule une reprise erronée. Refusé si son montant a déjà servi : dette déjà retenue en paie ou remboursée,
     * caution déjà restituée ou imputée.
     */
    public OpeningEntry cancel(long id, String reason) {
        session.requireOwner();
        String text = TextRules.normalize(reason);
        if (text == null) {
            throw ValidationException.of(FieldError.of("reason", "opening.cancel.reasonRequired"));
        }
        return tx.inTransaction(c -> {
            OpeningEntry e = openings.findById(id)
                    .orElseThrow(() -> ValidationException.of(FieldError.of(null, "opening.unknown")));
            if (!e.isValid()) {
                throw ValidationException.of(FieldError.of(null, "opening.alreadyCancelled"));
            }
            if (e.kind().rubric() != null) {
                Money left = driverLedger.balance(e.driverId()).of(e.kind().rubric());
                if (left.compareTo(e.amount()) < 0) {
                    throw ValidationException.of(FieldError.of(null, "opening.alreadyRecovered",
                            formats.money(left.isNegative() ? Money.zero(left.currency()) : left)));
                }
                driverLedger.post(e.driverId(), e.date(), e.kind().rubric(), -e.amount().minor(), LedgerSource.OPENING,
                        id, "Annulation de la reprise : " + text);
            } else if (e.kind() == OpeningKind.DEPOSIT) {
                deposits.cancelOpening(id, text);
            }
            OpeningEntry cancelled = e.cancelled(text);
            long version = openings.update(cancelled);
            audit.event(AUDIT_TYPE, id, AuditAction.CANCEL, Map.of("kind", e.kind().name(),
                    "amount", e.amount().minor()), text);
            return cancelled.withIdentity(id, version);
        });
    }
}
