package org.gu.fms.server.finance;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.finance.AccountRules;
import org.gu.fms.domain.finance.AccountType;
import org.gu.fms.domain.finance.FinancialAccount;
import org.gu.fms.server.finance.api.AccountRequest;
import org.gu.fms.server.finance.api.AccountView;
import org.gu.fms.server.finance.api.AccountsView;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.error.NotFoundException;
import org.gu.fms.server.platform.error.StaleDataException;
import org.gu.fms.server.settings.ModuleArea;
import org.gu.fms.server.settings.SettingsAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Treasury accounts (desktop AccountService), owner only. An account with movements keeps its opening balance,
 * opening date and type; it can be deactivated only with a zero balance (otherwise money would vanish from the
 * consolidated cash). Never deleted.
 */
@Service
@Transactional(readOnly = true)
public class AccountService {

    static final String AUDIT_TYPE = "financial_account";

    private final FinancialAccountRepository accounts;
    private final FinancialTransactionRepository transactions;
    private final CashClosingRepository closings;
    private final Ledger ledger;
    private final OrganizationService organisations;
    private final SettingsAccess access;
    private final AuditLog audit;
    private final Clock clock;

    public AccountService(FinancialAccountRepository accounts, FinancialTransactionRepository transactions,
                          CashClosingRepository closings, Ledger ledger, OrganizationService organisations,
                          SettingsAccess access, AuditLog audit, Clock clock) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.closings = closings;
        this.ledger = ledger;
        this.organisations = organisations;
        this.access = access;
        this.audit = audit;
        this.clock = clock;
    }

    public AccountsView list() {
        OrganizationEntity org = organisations.current();
        Map<Long, Long> balances = ledger.balances(org);
        List<AccountView> views = new ArrayList<>();
        long consolidated = 0;
        for (FinancialAccountEntity a : accounts.findByOrganisationIdOrderByIdAsc(org.getId())) {
            AccountView v = view(org, a, balances.getOrDefault(a.getId(), a.getOpeningBalance()));
            views.add(v);
            if (a.isIncludedInConsolidated()) {
                consolidated += v.balance();
            }
        }
        return new AccountsView(views, consolidated, org.getCurrency());
    }

    @Transactional
    public AccountView create(AccountRequest request) {
        access.requireEdit(ModuleArea.TREASURY_CONTROL);
        OrganizationEntity org = organisations.current();
        FinancialAccount a = AccountRules.normalize(toDomain(request, null, 0, org));
        List<FieldError> errors = new ArrayList<>(AccountRules.validate(a, organisations.today(org)));
        if (a.name() != null && accounts.nameTaken(org.getId(), a.name(), -1)) {
            errors.add(FieldError.of("name", "account.name.taken"));
        }
        ValidationException.throwIfAny(errors);
        Instant now = clock.instant();
        FinancialAccountEntity entity = new FinancialAccountEntity(org.getId(), now);
        entity.apply(a, now);
        entity = accounts.saveAndFlush(entity);
        AccountView view = view(org, entity, entity.getOpeningBalance());
        audit.created(AUDIT_TYPE, entity.getId(), view);
        return view;
    }

    @Transactional
    public AccountView update(long id, AccountRequest request) {
        access.requireEdit(ModuleArea.TREASURY_CONTROL);
        OrganizationEntity org = organisations.current();
        FinancialAccountEntity entity = accounts.lock(org.getId(), id).orElseThrow(() -> new NotFoundException(AUDIT_TYPE, id));
        if (request.version() == null || request.version() != entity.getVersion()) {
            throw new StaleDataException(AUDIT_TYPE, id, request.version() == null ? -1 : request.version());
        }
        FinancialAccount before = entity.toDomain(org.currencyUnit());
        long balance = ledger.balance(org, entity);
        AccountView beforeView = view(org, entity, balance);
        FinancialAccount a = AccountRules.normalize(toDomain(request, id, entity.getVersion(), org));
        List<FieldError> errors = new ArrayList<>(AccountRules.validate(a, organisations.today(org)));
        if (a.name() != null && accounts.nameTaken(org.getId(), a.name(), id)) {
            errors.add(FieldError.of("name", "account.name.taken"));
        }
        errors.addAll(AccountRules.validateChange(before, a, hasMovements(org, id)));
        if (before.active() && !a.active() && balance != 0) {
            errors.add(FieldError.of("active", "account.deactivateNonZero"));
        }
        ValidationException.throwIfAny(errors);
        entity.apply(a, clock.instant());
        entity = accounts.saveAndFlush(entity);
        AccountView after = view(org, entity, ledger.balance(org, entity));
        audit.updated(AUDIT_TYPE, id, beforeView, after, null);
        return after;
    }

    public boolean hasMovements(OrganizationEntity org, long accountId) {
        return transactions.existsByOrganisationIdAndAccountId(org.getId(), accountId)
                || closings.existsByOrganisationIdAndAccountId(org.getId(), accountId);
    }

    private AccountView view(OrganizationEntity org, FinancialAccountEntity a, long balance) {
        return new AccountView(a.getId(), a.getVersion(), a.getName(), a.getType(), a.getOpeningBalance(),
                a.getOpeningDate(), a.isIncludedInConsolidated(), a.isOverdraftAllowed(), a.isActive(),
                a.toDomain(org.currencyUnit()).notes(), balance, hasMovements(org, a.getId()),
                ledger.lockedThrough(org, a.getId()), org.getCurrency());
    }

    private static FinancialAccount toDomain(AccountRequest r, Long id, long version, OrganizationEntity org) {
        return new FinancialAccount(id, version, r.name(), r.type() == null ? AccountType.OTHER : r.type(),
                Inputs.money(r.openingBalance(), org.currencyUnit()), r.openingDate(),
                r.includedInConsolidated() == null || r.includedInConsolidated(),
                Boolean.TRUE.equals(r.overdraftAllowed()), r.active() == null || r.active(), r.notes());
    }
}
