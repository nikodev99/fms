package org.gu.fms.server.finance;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.document.DocumentType.DocumentSubject;
import org.gu.fms.domain.finance.*;
import org.gu.fms.server.doc.DocumentService;
import org.gu.fms.server.driver.DriverRepository;
import org.gu.fms.server.finance.api.DocumentPayment;
import org.gu.fms.server.finance.api.TransactionRequest;
import org.gu.fms.server.finance.api.TransactionView;
import org.gu.fms.server.finance.api.TransactionsView;
import org.gu.fms.server.fund.FundChoice;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.settings.ModuleArea;
import org.gu.fms.server.settings.SettingsAccess;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Transactions screen (desktop TransactionService + ReversalService): the ledger of a period, direct entries (create
 * only) and reversals. An entry produced by a module is reversed through its module: a transfer as a whole, a
 * payment of an intervention as is, a salary payment, an advance and an instalment through their
 * {@link ReversalHandler}; a collection by a credit note, a closing difference by reopening and a loan disbursement
 * by cancelling the loan, never here.
 */
@Service
@Transactional(readOnly = true)
public class TransactionService {

    private final FinancialTransactionRepository transactions;
    private final TransactionCategoryRepository categories;
    private final VehicleRepository vehicles;
    private final DriverRepository drivers;
    private final Ledger ledger;
    private final TransferService transfers;
    private final TreasuryNames names;
    private final OrganizationService organisations;
    private final SettingsAccess access;
    private final List<ReversalHandler> handlers;
    private final DocumentService documents;

    public TransactionService(FinancialTransactionRepository transactions, TransactionCategoryRepository categories,
                              VehicleRepository vehicles, DriverRepository drivers, Ledger ledger,
                              TransferService transfers, TreasuryNames names, OrganizationService organisations,
                              SettingsAccess access, List<ReversalHandler> handlers, DocumentService documents) {
        this.transactions = transactions;
        this.categories = categories;
        this.vehicles = vehicles;
        this.drivers = drivers;
        this.ledger = ledger;
        this.transfers = transfers;
        this.names = names;
        this.organisations = organisations;
        this.access = access;
        this.handlers = List.copyOf(handlers);
        this.documents = documents;
    }

    /** Entries dated in [from, to], newest first, optionally of one account, direction, category or vehicle. */
    public TransactionsView list(LocalDate from, LocalDate to, Long accountId, TransactionDirection direction,
                                 Long categoryId, Long vehicleId) {
        OrganizationEntity org = organisations.current();
        TreasuryNames.Names n = names.load(org.getId());
        List<TransactionView> rows = transactions.findByOrganisationIdAndDateBetweenOrderByDateDescIdDesc(org.getId(),
                        from, to).stream()
                .filter(t -> accountId == null || accountId.equals(t.getAccountId()))
                .filter(t -> direction == null || direction == t.getDirection())
                .filter(t -> categoryId == null || categoryId.equals(t.getCategoryId()))
                .filter(t -> vehicleId == null || vehicleId.equals(t.getVehicleId()))
                .map(t -> view(t, n, org))
                .toList();
        long inflows = 0;
        long outflows = 0;
        for (TransactionView v : rows) {
            if (v.nature() == TransactionNature.TRANSFER) {
                continue;
            }
            if (v.direction() == TransactionDirection.INFLOW) {
                inflows += v.amount();
            } else {
                outflows += v.amount();
            }
        }
        return new TransactionsView(rows, inflows, outflows, inflows - outflows, org.getCurrency());
    }

    @Transactional
    public TransactionView create(TransactionRequest r) {
        access.requireEdit(ModuleArea.TREASURY);
        OrganizationEntity org = organisations.current();
        List<FieldError> errors = new ArrayList<>();
        categories.findByIdAndOrganisationId(r.categoryId() == null ? -1L : r.categoryId(), org.getId())
                .filter(c -> !c.isDirectEntry())
                .ifPresent(c -> errors.add(FieldError.of("categoryId", "transaction.category.notDirect", c.getName())));
        if (r.vehicleId() != null && vehicles.findByIdAndOrganisationId(r.vehicleId(), org.getId()).isEmpty()) {
            errors.add(FieldError.of("vehicleId", "transaction.vehicle.unknown"));
        }
        if (r.driverId() != null && drivers.findByIdAndOrganisationId(r.driverId(), org.getId()).isEmpty()) {
            errors.add(FieldError.of("driverId", "transaction.driver.unknown"));
        }
        if (r.fundId() != null && r.direction() == TransactionDirection.OUTFLOW && !access.roleCanEdit(ModuleArea.FUNDS)) {
            // the cashier records the outflow, the category says which fund pays it; choosing is the owner's
            errors.add(FieldError.of("fundId", "fund.choice.role"));
        }
        DocumentPayment doc = r.document();
        Long docOwner = null;
        if (doc != null) {
            if (r.direction() != TransactionDirection.OUTFLOW) {
                errors.add(FieldError.of("document", "transaction.document.outflowOnly"));
            } else if (doc.typeId() == null || doc.subject() == null) {
                errors.add(FieldError.of("document", "validation.required"));
            } else {
                docOwner = doc.subject() == DocumentSubject.VEHICLE ? r.vehicleId() : r.driverId();
                if (docOwner == null) {
                    errors.add(FieldError.of(doc.subject() == DocumentSubject.VEHICLE ? "vehicleId" : "driverId",
                            "transaction.document.ownerRequired"));
                }
            }
        }
        ValidationException.throwIfAny(errors);
        FinancialTransaction draft = new FinancialTransaction(null, 0, r.date(), null, r.direction(), r.categoryId(),
                null, r.accountId(), Inputs.money(r.amount(), org.currencyUnit()), r.vehicleId(), r.driverId(),
                r.label(), r.reference(), TransactionSource.MANUAL, null, null, null, null);
        FinancialTransactionEntity saved = FundChoice.with(
                r.direction() == TransactionDirection.OUTFLOW ? r.fundId() : null, () -> ledger.post(org, draft));
        if (doc != null) {
            // the document paid is renewed in the same transaction: a refused renewal cancels the outflow too
            documents.paid(org, doc.subject(), docOwner, doc.typeId(), doc.number(),
                    doc.issuedOn() == null ? saved.getDate() : doc.issuedOn(), doc.expiresOn(), saved.getId());
        }
        return view(saved, names.load(org.getId()), org);
    }

    /** Reverses an entry today (owner), with a reason; returns the reversal. */
    @Transactional
    public TransactionView reverse(long id, String reasonInput) {
        access.requireEdit(ModuleArea.TREASURY_CONTROL);
        OrganizationEntity org = organisations.current();
        String reason = TextRules.normalize(reasonInput);
        if (reason == null) {
            throw ValidationException.of(FieldError.of("reason", "transaction.reversal.reasonRequired"));
        }
        if (reason.length() > TransactionRules.REASON_MAX) {
            throw ValidationException.of(FieldError.of("reason", "validation.maxLength", TransactionRules.REASON_MAX));
        }
        FinancialTransactionEntity t = transactions.findByIdAndOrganisationId(id, org.getId())
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "transaction.unknown")));
        String refusal = refusal(t);
        if (refusal != null) {
            throw ValidationException.of(FieldError.of(null, refusal));
        }
        FinancialTransactionEntity reversal;
        ReversalHandler handler = handlers.stream().filter(h -> h.sources().contains(t.getSource())).findFirst()
                .orElse(null);
        if (handler != null) {
            reversal = handler.reverse(org, t, reason);
        } else if (t.getSource() == TransactionSource.TRANSFER) {
            transfers.reverseFromLedger(org, t.getSourceId(), reason);
            FinancialTransactionEntity reloaded = transactions.findByIdAndOrganisationId(id, org.getId()).orElseThrow();
            reversal = transactions.findByIdAndOrganisationId(Objects.requireNonNull(reloaded.getReversedById()),
                    org.getId()).orElseThrow();
        } else {
            reversal = ledger.reverse(org, id, reason, ledger.today(org));
        }
        return view(reversal, names.load(org.getId()), org);
    }

    /** Why this entry cannot be reversed from the Transactions screen; null = it can. */
    static String refusal(FinancialTransactionEntity t) {
        if (t.getReversalOfId() != null) {
            return "transaction.reversal.ofReversal";
        }
        if (t.getReversedById() != null) {
            return "transaction.reversal.already";
        }
        return switch (t.getSource()) {
            case MANUAL, MAINTENANCE, TRANSFER, PAYROLL, ADVANCE, LOAN -> null;
            case COLLECTION -> "transaction.reversal.collection";
            case CASH_CLOSING -> "transaction.reversal.closing";
            case LOAN_DISBURSEMENT -> "loan.reversal.disbursement";
            default -> "transaction.reversal.unsupported";
        };
    }

    public static TransactionView view(FinancialTransactionEntity t, TreasuryNames.Names n, OrganizationEntity org) {
        return new TransactionView(t.getId(), t.getDate(), t.getRecordedAt(), t.getDirection(), t.getCategoryId(),
                n.category(t.getCategoryId()), t.getNature(), t.getAccountId(), n.account(t.getAccountId()),
                t.getAmount(), t.getVehicleId(), n.vehicle(t.getVehicleId()), t.getDriverId(),
                n.driver(t.getDriverId()), t.getLabel(), t.getReference(), t.getSource(), t.getSourceId(),
                t.getReversalOfId(), t.getReversedById(), t.getUserName(), refusal(t), org.getCurrency());
    }
}
