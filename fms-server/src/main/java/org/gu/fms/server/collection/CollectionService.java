package org.gu.fms.server.collection;

import org.gu.fms.domain.collection.*;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.finance.FinancialTransaction;
import org.gu.fms.domain.finance.SystemCategory;
import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.domain.finance.TransactionSource;
import org.gu.fms.server.collection.api.CollectionRequest;
import org.gu.fms.server.collection.api.CollectionView;
import org.gu.fms.server.collection.api.CollectionsView;
import org.gu.fms.server.driver.DriverRepository;
import org.gu.fms.server.finance.FinancialTransactionEntity;
import org.gu.fms.server.finance.FinancialTransactionRepository;
import org.gu.fms.server.finance.Ledger;
import org.gu.fms.server.finance.TreasuryNames;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.crud.DisplayFormats;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.error.NotFoundException;
import org.gu.fms.server.platform.error.StaleDataException;
import org.gu.fms.server.settings.ModuleArea;
import org.gu.fms.server.settings.SettingsAccess;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Driver collections (desktop CollectionService, instructions §4.3):
 * <ul>
 *   <li>creation: collection + linked inflow of the ledger, in one transaction;</li>
 *   <li>change: only today's collection, neither pointed nor closed, with a reason; its entry follows;</li>
 *   <li>credit note: cancels a collection entirely, dated today; its entry is reversed;</li>
 *   <li>collection or credit note on a day already pointed for the driver: regularisation on his account.</li>
 * </ul>
 * Always attributed to the driver who paid and the vehicle concerned, never to the primary driver by default.
 */
@Service
@Transactional(readOnly = true)
public class CollectionService {

    static final String AUDIT_TYPE = "collection";

    private final CollectionEntryRepository collections;
    private final DailyPointService points;
    private final DriverRepository drivers;
    private final VehicleRepository vehicles;
    private final FinancialTransactionRepository transactions;
    private final Ledger ledger;
    private final DriverLedgerService driverLedger;
    private final TreasuryNames names;
    private final OrganizationService organisations;
    private final SettingsAccess access;
    private final AuditLog audit;
    private final Clock clock;

    public CollectionService(CollectionEntryRepository collections, DailyPointService points, DriverRepository drivers,
                             VehicleRepository vehicles, FinancialTransactionRepository transactions, Ledger ledger,
                             DriverLedgerService driverLedger, TreasuryNames names, OrganizationService organisations,
                             SettingsAccess access, AuditLog audit, Clock clock) {
        this.collections = collections;
        this.points = points;
        this.drivers = drivers;
        this.vehicles = vehicles;
        this.transactions = transactions;
        this.ledger = ledger;
        this.driverLedger = driverLedger;
        this.names = names;
        this.organisations = organisations;
        this.access = access;
        this.audit = audit;
        this.clock = clock;
    }

    /** Collections and credit notes dated in [from, to], newest first, optionally of one driver. */
    public CollectionsView list(LocalDate from, LocalDate to, Long driverId) {
        OrganizationEntity org = organisations.current();
        TreasuryNames.Names n = names.load(org.getId());
        List<CollectionEntryEntity> rows = collections.findByOrganisationIdAndDateBetweenOrderByDateDescIdDesc(
                org.getId(), from, to);
        Map<Long, Long> creditNotes = new HashMap<>();
        rows.stream().filter(c -> c.getOriginId() != null).forEach(c -> creditNotes.put(c.getOriginId(), c.getId()));
        // what locks a collection, read once for the whole list
        LocalDate today = ledger.today(org);
        Map<Long, LocalDate> lockedThrough = new HashMap<>();
        n.accounts().keySet().forEach(a -> lockedThrough.put(a, ledger.lockedThrough(org, a)));
        Set<String> pointed = points.pointedKeys(org, from, to);
        List<CollectionView> views = rows.stream()
                .filter(c -> driverId == null || driverId.equals(c.getDriverId()))
                .map(c -> {
                    LocalDate locked = lockedThrough.get(c.getAccountId());
                    String lock = CollectionRules.lockReason(c.toDomain(org.currencyUnit()), today,
                            pointed.contains(c.getDriverId() + ":" + c.getDate()),
                            locked != null && !c.getDate().isAfter(locked));
                    return view(org, c, n, creditNotes.get(c.getId()), lock);
                })
                .toList();
        long received = 0;
        int entries = 0;
        for (CollectionView v : views) {
            received += v.kind() == CollectionKind.CREDIT_NOTE ? -v.amount() : v.amount();
            entries += v.kind() == CollectionKind.COLLECTION ? 1 : 0;
        }
        return new CollectionsView(views, received, entries, org.getCurrency());
    }

    @Transactional
    public CollectionView create(CollectionRequest r) {
        access.requireEdit(ModuleArea.CASH);
        OrganizationEntity org = organisations.current();
        CollectionEntry c = CollectionRules.normalize(toDomain(r, null, 0, org));
        List<FieldError> errors = new ArrayList<>(CollectionRules.validate(c, ledger.today(org)));
        ledger.checkStart(c.date(), errors);
        checkParties(org, c, errors);
        ValidationException.throwIfAny(errors);
        Instant now = clock.instant();
        String user = ledger.user();
        CollectionEntry draft = new CollectionEntry(null, 0, c.date(), now, c.driverId(), c.vehicleId(), c.accountId(),
                c.amount(), CollectionKind.COLLECTION, CollectionStatus.VALID, null, null, user, null, c.notes());
        CollectionEntryEntity entity = collections.saveAndFlush(new CollectionEntryEntity(org.getId(), draft, now));
        TreasuryNames.Names n = names.load(org.getId());
        FinancialTransactionEntity posted = ledger.post(org, new FinancialTransaction(null, 0, c.date(), null,
                TransactionDirection.INFLOW, ledger.system(org, SystemCategory.COLLECTION).getId(), null,
                c.accountId(), c.amount(), c.vehicleId(), c.driverId(), label(n, c.driverId()), null,
                TransactionSource.COLLECTION, entity.getId(), null, null, null));
        entity.linkTransaction(posted.getId(), now);
        entity = collections.saveAndFlush(entity);
        CollectionView view = view(org, entity, n, null);
        audit.created(AUDIT_TYPE, entity.getId(), view);
        if (points.isPointed(org, c.driverId(), c.date())) {
            driverLedger.post(org, c.driverId(), ledger.today(org), LedgerRubric.SHORTAGE, -c.amount().minor(),
                    LedgerSource.REGULARISATION, entity.getId(), "Versement après point du " + DisplayFormats.date(c.date()));
        }
        return view;
    }

    /** Today's change (reason required). */
    @Transactional
    public CollectionView update(long id, CollectionRequest r) {
        access.requireEdit(ModuleArea.CASH);
        OrganizationEntity org = organisations.current();
        CollectionEntryEntity entity = collections.findByIdAndOrganisationId(id, org.getId())
                .orElseThrow(() -> new NotFoundException(AUDIT_TYPE, id));
        if (r.version() == null || r.version() != entity.getVersion()) {
            throw new StaleDataException(AUDIT_TYPE, id, r.version() == null ? -1 : r.version());
        }
        CollectionEntry before = entity.toDomain(org.currencyUnit());
        String lock = lockReason(org, entity);
        if (lock != null) {
            throw ValidationException.of(FieldError.of(null, lock));
        }
        CollectionEntry c = CollectionRules.normalize(toDomain(r, id, entity.getVersion(), org));
        List<FieldError> errors = new ArrayList<>(CollectionRules.validate(c, ledger.today(org)));
        errors.addAll(CollectionRules.validateChange(before, c));
        checkParties(org, c, errors);
        ValidationException.throwIfAny(errors);
        TreasuryNames.Names n = names.load(org.getId());
        CollectionView beforeView = view(org, entity, n, null);
        FinancialTransactionEntity entry = transactions.findByIdAndOrganisationId(entity.getTransactionId(), org.getId())
                .orElseThrow();
        FinancialTransaction after = new FinancialTransaction(entry.getId(), entry.getVersion(), entry.getDate(),
                entry.getRecordedAt(), entry.getDirection(), entry.getCategoryId(), entry.getNature(), c.accountId(),
                c.amount(), c.vehicleId(), c.driverId(), label(n, c.driverId()), entry.getReference(),
                entry.getSource(), entry.getSourceId(), null, null, entry.getUserName());
        ledger.amendCollection(org, entry, after, c.reason());
        entity.amend(c, clock.instant());
        entity = collections.saveAndFlush(entity);
        CollectionView view = view(org, entity, n, null);
        audit.updated(AUDIT_TYPE, id, beforeView, view, c.reason());
        return view;
    }

    /** Credit note: cancels the collection entirely, dated today. */
    @Transactional
    public CollectionView creditNote(long id, String reasonInput) {
        access.requireEdit(ModuleArea.CASH);
        OrganizationEntity org = organisations.current();
        CollectionEntryEntity origin = collections.findByIdAndOrganisationId(id, org.getId())
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "collection.unknown")));
        if (origin.getKind() == CollectionKind.CREDIT_NOTE) {
            throw ValidationException.of(FieldError.of(null, "collection.locked.creditNote"));
        }
        if (origin.getStatus() != CollectionStatus.VALID) {
            throw ValidationException.of(FieldError.of(null, "collection.locked.credited"));
        }
        String reason = TextRules.normalize(reasonInput);
        if (reason == null) {
            throw ValidationException.of(FieldError.of("reason", "collection.reasonRequired"));
        }
        if (reason.length() > CollectionRules.REASON_MAX) {
            throw ValidationException.of(FieldError.of("reason", "validation.maxLength", CollectionRules.REASON_MAX));
        }
        LocalDate today = ledger.today(org);
        Instant now = clock.instant();
        CollectionEntry draft = CollectionRules.creditNoteFor(origin.toDomain(org.currencyUnit()), today, now,
                ledger.user(), reason);
        CollectionEntryEntity note = collections.saveAndFlush(new CollectionEntryEntity(org.getId(), draft, now));
        FinancialTransactionEntity reversal = ledger.reverse(org, origin.getTransactionId(), reason, today);
        note.linkTransaction(reversal.getId(), now);
        note = collections.saveAndFlush(note);
        TreasuryNames.Names n = names.load(org.getId());
        CollectionView beforeView = view(org, origin, n, null);
        origin.credit(now);
        origin = collections.saveAndFlush(origin);
        CollectionView noteView = view(org, note, n, null);
        audit.created(AUDIT_TYPE, note.getId(), noteView);
        audit.updated(AUDIT_TYPE, origin.getId(), beforeView, view(org, origin, n, note.getId()), reason);
        if (points.isPointed(org, origin.getDriverId(), today)) {
            driverLedger.post(org, origin.getDriverId(), today, LedgerRubric.SHORTAGE, origin.getAmount(),
                    LedgerSource.REGULARISATION, note.getId(), "Avoir après point du " + DisplayFormats.date(today));
        }
        return noteView;
    }

    /** Why this collection cannot be changed directly; null = changeable today. */
    String lockReason(OrganizationEntity org, CollectionEntryEntity c) {
        LocalDate locked = ledger.lockedThrough(org, c.getAccountId());
        return CollectionRules.lockReason(c.toDomain(org.currencyUnit()), ledger.today(org),
                points.isPointed(org, c.getDriverId(), c.getDate()), locked != null && !c.getDate().isAfter(locked));
    }

    private void checkParties(OrganizationEntity org, CollectionEntry c, List<FieldError> errors) {
        if (c.driverId() != null && drivers.findByIdAndOrganisationId(c.driverId(), org.getId()).isEmpty()) {
            errors.add(FieldError.of("driverId", "collection.driver.unknown"));
        }
        if (c.vehicleId() != null && vehicles.findByIdAndOrganisationId(c.vehicleId(), org.getId()).isEmpty()) {
            errors.add(FieldError.of("vehicleId", "collection.vehicle.unknown"));
        }
    }

    private static String label(TreasuryNames.Names n, Long driverId) {
        return "Versement — " + n.driver(driverId);
    }

    private CollectionView view(OrganizationEntity org, CollectionEntryEntity c, TreasuryNames.Names n,
                                Long creditNoteId) {
        return view(org, c, n, creditNoteId, lockReason(org, c));
    }

    private static CollectionView view(OrganizationEntity org, CollectionEntryEntity c, TreasuryNames.Names n,
                                       Long creditNoteId, String lockReason) {
        return new CollectionView(c.getId(), c.getVersion(), c.getDate(), c.getRecordedAt(), c.getDriverId(),
                n.driver(c.getDriverId()), c.getVehicleId(), n.vehicle(c.getVehicleId()), c.getAccountId(),
                n.account(c.getAccountId()), c.getAmount(), c.getKind(), c.getStatus(), c.getOriginId(), creditNoteId,
                c.getCashier(), c.getReason(), c.getNotes(), lockReason, org.getCurrency());
    }

    private static CollectionEntry toDomain(CollectionRequest r, Long id, long version, OrganizationEntity org) {
        return new CollectionEntry(id, version, r.date(), null, r.driverId(), r.vehicleId(), r.accountId(),
                Inputs.money(r.amount(), org.currencyUnit()), CollectionKind.COLLECTION, CollectionStatus.VALID, null,
                null, null, r.reason(), r.notes());
    }
}
