package org.gu.fms.server.payroll;

import org.gu.fms.domain.collection.*;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.finance.*;
import org.gu.fms.domain.loan.*;
import org.gu.fms.domain.money.Money;
import org.gu.fms.server.collection.DriverLedgerService;
import org.gu.fms.server.driver.DriverEntity;
import org.gu.fms.server.driver.DriverRepository;
import org.gu.fms.server.finance.*;
import org.gu.fms.server.finance.api.TransactionView;
import org.gu.fms.server.loan.api.*;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.payroll.api.AdvanceRequest;
import org.gu.fms.server.platform.crud.DisplayFormats;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.settings.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * Salary advances (desktop AdvanceService): an outflow of an account (nature "driver account", outside the result)
 * and a debt on the driver account, recovered at payroll; a repayment in cash is the opposite. For these entries the
 * origin is the driver ({@code sourceId} = driver); the driver-account movement references the transaction.
 * A wrong movement is reversed from the Transactions screen (owner): it also leaves the driver account.
 */
@Service
@Transactional(readOnly = true)
public class AdvanceService implements ReversalHandler {

    private final FinancialTransactionRepository transactions;
    private final DriverRepository drivers;
    private final DriverLedgerService driverLedger;
    private final Ledger ledger;
    private final TreasuryNames names;
    private final OrganizationService organisations;
    private final SettingsAccess access;

    public AdvanceService(FinancialTransactionRepository transactions, DriverRepository drivers,
                          DriverLedgerService driverLedger, Ledger ledger, TreasuryNames names,
                          OrganizationService organisations, SettingsAccess access) {
        this.transactions = transactions;
        this.drivers = drivers;
        this.driverLedger = driverLedger;
        this.ledger = ledger;
        this.names = names;
        this.organisations = organisations;
        this.access = access;
    }

    /** Advances and repayments, reversals included, newest first. */
    public List<TransactionView> movements() {
        OrganizationEntity org = organisations.current();
        TreasuryNames.Names n = names.load(org.getId());
        return transactions.findByOrganisationIdAndSourceOrderByDateDescIdDesc(org.getId(), TransactionSource.ADVANCE)
                .stream().map(t -> TransactionService.view(t, n, org)).toList();
    }

    @Transactional
    public TransactionView grant(AdvanceRequest r) {
        access.requireEdit(ModuleArea.TREASURY);
        OrganizationEntity org = organisations.current();
        DriverEntity d = driver(org, r.driverId(), true);
        FinancialTransactionEntity posted = ledger.post(org, movement(org, TransactionDirection.OUTFLOW,
                SystemCategory.SALARY_ADVANCE, d, r, "Avance sur salaire — "));
        driverLedger.post(org, d.getId(), posted.getDate(), LedgerRubric.ADVANCE, posted.getAmount(),
                LedgerSource.ADVANCE, posted.getId(), posted.getLabel());
        return TransactionService.view(posted, names.load(org.getId()), org);
    }

    @Transactional
    public TransactionView repay(AdvanceRequest r) {
        access.requireEdit(ModuleArea.TREASURY);
        OrganizationEntity org = organisations.current();
        DriverEntity d = driver(org, r.driverId(), false);
        Money due = driverLedger.balance(org, d.getId()).advanceDue();
        if (r.amount() != null && r.amount() > due.minor()) {
            throw ValidationException.of(FieldError.of("amount", "advance.repayAboveDue",
                    DisplayFormats.money(Math.max(due.minor(), 0), org.currencyUnit())));
        }
        FinancialTransactionEntity posted = ledger.post(org, movement(org, TransactionDirection.INFLOW,
                SystemCategory.ADVANCE_REPAYMENT, d, r, "Remboursement d'avance — "));
        driverLedger.post(org, d.getId(), posted.getDate(), LedgerRubric.ADVANCE, -posted.getAmount(),
                LedgerSource.ADVANCE_REPAYMENT, posted.getId(), posted.getLabel());
        return TransactionService.view(posted, names.load(org.getId()), org);
    }

    // ------------------------------------------------------------------ reversal from the Transactions screen

    @Override
    public Set<TransactionSource> sources() {
        return Set.of(TransactionSource.ADVANCE);
    }

    /** The reversed advance (or repayment) also leaves the driver account (TransactionService checks the owner). */
    @Override
    @Transactional
    public FinancialTransactionEntity reverse(OrganizationEntity org, FinancialTransactionEntity original,
                                              String reason) {
        FinancialTransactionEntity reversal = ledger.reverse(org, original.getId(), reason, organisations.today(org));
        String label = "Annulation : " + reason;
        driverLedger.reverseBySource(org, LedgerSource.ADVANCE, original.getId(), reversal.getDate(), label);
        driverLedger.reverseBySource(org, LedgerSource.ADVANCE_REPAYMENT, original.getId(), reversal.getDate(), label);
        return reversal;
    }

    private DriverEntity driver(OrganizationEntity org, Long driverId, boolean mustBeActive) {
        if (driverId == null) {
            throw ValidationException.of(FieldError.of("driverId", "validation.required"));
        }
        DriverEntity d = drivers.findByIdAndOrganisationId(driverId, org.getId())
                .orElseThrow(() -> ValidationException.of(FieldError.of("driverId", "collection.driver.unknown")));
        if (mustBeActive && !d.getStatus().canBeAssigned()) {
            throw ValidationException.of(FieldError.of("driverId", "advance.driverNotActive", d.displayName()));
        }
        return d;
    }

    private FinancialTransaction movement(OrganizationEntity org, TransactionDirection direction,
                                          SystemCategory category, DriverEntity d, AdvanceRequest r, String prefix) {
        String text = TextRules.normalizeSpaces(r.label());
        return new FinancialTransaction(null, 0, r.date(), null, direction, ledger.system(org, category).getId(), null,
                r.accountId(), Inputs.money(r.amount(), org.currencyUnit()), null, d.getId(),
                text == null ? prefix + d.displayName() : text, null, TransactionSource.ADVANCE, d.getId(), null, null,
                null);
    }
}
