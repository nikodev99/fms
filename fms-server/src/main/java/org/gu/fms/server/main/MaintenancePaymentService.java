package org.gu.fms.server.main;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.finance.FinancialTransaction;
import org.gu.fms.domain.finance.SystemCategory;
import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.domain.finance.TransactionSource;
import org.gu.fms.domain.maintenance.MaintenanceEvent;
import org.gu.fms.domain.money.Money;
import org.gu.fms.server.finance.*;
import org.gu.fms.server.finance.api.TransactionView;
import org.gu.fms.server.main.api.PaymentRequest;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.crud.DisplayFormats;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.settings.ModuleArea;
import org.gu.fms.server.settings.SettingsAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Payment of an intervention (desktop MaintenancePaymentService, ADR SaaS-005 #4): an outflow "Maintenance and
 * repairs" linked to the intervention, in one or several payments, never beyond the cost. Every intervention is to be
 * paid: unpaid, it warns, and blocks after 24 hours (alerts). A wrong payment is reversed from the Transactions screen
 * (owner); the intervention is then to pay again.
 */
@Service
@Transactional(readOnly = true)
public class MaintenancePaymentService {

    private final MaintenanceEventRepository events;
    private final FinancialTransactionRepository transactions;
    private final Ledger ledger;
    private final TreasuryNames names;
    private final OrganizationService organisations;
    private final SettingsAccess access;

    public MaintenancePaymentService(MaintenanceEventRepository events, FinancialTransactionRepository transactions,
                                     Ledger ledger, TreasuryNames names, OrganizationService organisations,
                                     SettingsAccess access) {
        this.events = events;
        this.transactions = transactions;
        this.ledger = ledger;
        this.names = names;
        this.organisations = organisations;
        this.access = access;
    }

    /** Entries of an intervention: payments and their reversals, oldest first. */
    public List<TransactionView> payments(long eventId) {
        OrganizationEntity org = organisations.current();
        TreasuryNames.Names n = names.load(org.getId());
        return transactions.findByOrganisationIdAndSourceAndSourceIdOrderByIdAsc(org.getId(),
                        TransactionSource.MAINTENANCE, eventId).stream()
                .map(t -> TransactionService.view(t, n, org)).toList();
    }

    @Transactional
    public TransactionView pay(long eventId, PaymentRequest r) {
        access.requireEdit(ModuleArea.TREASURY);
        OrganizationEntity org = organisations.current();
        MaintenanceEventEntity e = events.findByIdAndOrganisationId(eventId, org.getId())
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "maintenance.event.unknown")));
        if (e.getStatus() != MaintenanceEvent.MaintenanceEventStatus.RECORDED) {
            throw ValidationException.of(FieldError.of(null, "maintenance.payment.cancelledEvent"));
        }
        long remaining = e.getCost() - transactions.paidFor(org.getId(), TransactionSource.MAINTENANCE.name(), eventId);
        Money amount = Inputs.money(r.amount(), org.currencyUnit());
        if (amount != null && amount.minor() > remaining) {
            throw ValidationException.of(FieldError.of("amount", "maintenance.payment.aboveRemaining",
                    DisplayFormats.money(Math.max(remaining, 0), org.currencyUnit())));
        }
        String label = "Intervention du " + DisplayFormats.date(e.getDate())
                + (e.toDomain(org.currencyUnit()).supplier() == null ? ""
                : " — " + e.toDomain(org.currencyUnit()).supplier());
        FinancialTransactionEntity saved = ledger.post(org, new FinancialTransaction(null, 0, r.date(), null,
                TransactionDirection.OUTFLOW, ledger.system(org, SystemCategory.MAINTENANCE).getId(), null,
                r.accountId(), amount, e.getVehicleId(), null, label, TextRules.normalizeSpaces(r.reference()),
                TransactionSource.MAINTENANCE, e.getId(), null, null, null));
        return TransactionService.view(saved, names.load(org.getId()), org);
    }
}
