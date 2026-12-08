package org.gu.fms.server.finance;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.finance.*;
import org.gu.fms.domain.money.Money;
import org.gu.fms.server.finance.api.TransferRequest;
import org.gu.fms.server.finance.api.TransferView;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.settings.ModuleArea;
import org.gu.fms.server.settings.SettingsAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Internal transfers (desktop TransferService): an outflow of the source account and an inflow of the destination,
 * nature TRANSFER (neutral for the consolidated cash and the result), plus the fee as a real expense of the source
 * account. Reversal (owner): the entries are reversed together, dated today, the inflow first (it takes the money
 * back from the destination account).
 */
@Service
@Transactional(readOnly = true)
public class TransferService {

    static final String AUDIT_TYPE = "account_transfer";

    private final AccountTransferRepository transfers;
    private final Ledger ledger;
    private final TreasuryNames names;
    private final OrganizationService organisations;
    private final SettingsAccess access;
    private final AuditLog audit;
    private final Clock clock;

    public TransferService(AccountTransferRepository transfers, Ledger ledger, TreasuryNames names,
                           OrganizationService organisations, SettingsAccess access, AuditLog audit, Clock clock) {
        this.transfers = transfers;
        this.ledger = ledger;
        this.names = names;
        this.organisations = organisations;
        this.access = access;
        this.audit = audit;
        this.clock = clock;
    }

    public List<TransferView> list(LocalDate from, LocalDate to) {
        OrganizationEntity org = organisations.current();
        TreasuryNames.Names n = names.load(org.getId());
        return transfers.findByOrganisationIdAndDateBetweenOrderByDateDescIdDesc(org.getId(), from, to).stream()
                .map(t -> view(t, n, org)).toList();
    }

    @Transactional
    public TransferView create(TransferRequest r) {
        access.requireEdit(ModuleArea.TREASURY);
        OrganizationEntity org = organisations.current();
        Money fee = Inputs.money(r.fee(), org.currencyUnit());
        AccountTransfer input = new AccountTransfer(null, 0, r.date(), r.fromAccountId(), r.toAccountId(),
                Inputs.money(r.amount(), org.currencyUnit()), fee == null || fee.isZero() ? null : fee,
                TextRules.normalizeSpaces(r.label()), TextRules.normalizeSpaces(r.reference()), null, null, null,
                TransferStatus.VALID, null, ledger.user());
        ValidationException.throwIfAny(TransferRules.validate(input, ledger.today(org)));
        TreasuryNames.Names n = names.load(org.getId());
        if (!n.accounts().containsKey(input.fromAccountId())) {
            throw ValidationException.of(FieldError.of("fromAccountId", "transaction.account.unknown"));
        }
        if (!n.accounts().containsKey(input.toAccountId())) {
            throw ValidationException.of(FieldError.of("toAccountId", "transaction.account.unknown"));
        }
        Instant now = clock.instant();
        AccountTransferEntity entity = transfers.saveAndFlush(new AccountTransferEntity(org.getId(), input, now));
        String text = input.label() != null ? input.label()
                : n.account(input.fromAccountId()) + " → " + n.account(input.toAccountId());
        long out = ledger.post(org, leg(org, entity, TransactionDirection.OUTFLOW, SystemCategory.TRANSFER_OUT,
                input.fromAccountId(), input.amount(), text)).getId();
        long in = ledger.post(org, leg(org, entity, TransactionDirection.INFLOW, SystemCategory.TRANSFER_IN,
                input.toAccountId(), input.amount(), text)).getId();
        Long feeId = input.hasFee() ? ledger.post(org, leg(org, entity, TransactionDirection.OUTFLOW,
                SystemCategory.BANK_FEES, input.fromAccountId(), input.fee(), text)).getId() : null;
        entity.link(out, in, feeId, now);
        entity = transfers.saveAndFlush(entity);
        TransferView view = view(entity, n, org);
        audit.created(AUDIT_TYPE, entity.getId(), view);
        return view;
    }

    /** Reverses a transfer (owner), with a reason. */
    @Transactional
    public TransferView reverse(long id, String reasonInput) {
        access.requireEdit(ModuleArea.TREASURY_CONTROL);
        OrganizationEntity org = organisations.current();
        String reason = TextRules.normalize(reasonInput);
        if (reason == null) {
            throw ValidationException.of(FieldError.of("reason", "transaction.reversal.reasonRequired"));
        }
        if (reason.length() > TransactionRules.REASON_MAX) {
            throw ValidationException.of(FieldError.of("reason", "validation.maxLength", TransactionRules.REASON_MAX));
        }
        AccountTransferEntity reversed = reverseFromLedger(org, id, reason);
        return view(reversed, names.load(org.getId()), org);
    }

    /** Reversal of the whole transfer, the caller having checked the role and the reason. */
    @Transactional
    public AccountTransferEntity reverseFromLedger(OrganizationEntity org, long id, String reason) {
        AccountTransferEntity t = transfers.findByIdAndOrganisationId(id, org.getId())
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "transfer.unknown")));
        if (t.getStatus() == TransferStatus.REVERSED) {
            throw ValidationException.of(FieldError.of(null, "transfer.alreadyReversed"));
        }
        LocalDate today = ledger.today(org);
        reverseLeg(org, t.getInTransactionId(), reason, today);
        reverseLeg(org, t.getOutTransactionId(), reason, today);
        reverseLeg(org, t.getFeeTransactionId(), reason, today);
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", t.getStatus().name());
        before.put("amount", t.getAmount());
        t.reverse(reason, clock.instant());
        t = transfers.saveAndFlush(t);
        audit.updated(AUDIT_TYPE, t.getId(), before, Map.of("status", TransferStatus.REVERSED.name()), reason);
        return t;
    }

    private void reverseLeg(OrganizationEntity org, Long txId, String reason, LocalDate today) {
        if (txId != null) {
            ledger.reverse(org, txId, reason, today);
        }
    }

    private FinancialTransaction leg(OrganizationEntity org, AccountTransferEntity t, TransactionDirection direction,
                                     SystemCategory category, Long accountId, Money amount, String label) {
        return new FinancialTransaction(null, 0, t.getDate(), null, direction, ledger.system(org, category).getId(),
                null, accountId, amount, null, null, label, t.getReference(), TransactionSource.TRANSFER, t.getId(),
                null, null, null);
    }

    static TransferView view(AccountTransferEntity t, TreasuryNames.Names n, OrganizationEntity org) {
        return new TransferView(t.getId(), t.getVersion(), t.getDate(), t.getFromAccountId(),
                n.account(t.getFromAccountId()), t.getToAccountId(), n.account(t.getToAccountId()), t.getAmount(),
                t.getFee(), t.getLabel(), t.getReference(), t.getStatus(), t.getReversalReason(), t.getUserName(),
                t.getCreatedAt(), org.getCurrency());
    }
}
