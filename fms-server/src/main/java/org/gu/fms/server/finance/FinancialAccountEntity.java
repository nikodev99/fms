package org.gu.fms.server.finance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.finance.AccountType;
import org.gu.fms.domain.finance.FinancialAccount;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.server.platform.crud.TenantEntity;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Persistence of a {@link FinancialAccount}. The balance is never stored (opening balance + ledger); opening balance,
 * opening date and type are frozen by the database once the account has movements or closings.
 */
@Entity
@Table(name = "financial_account")
public class FinancialAccountEntity implements TenantEntity<FinancialAccount> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(nullable = false, length = 60)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private AccountType type;

    @Column(name = "opening_balance", nullable = false)
    private long openingBalance;

    @Column(name = "opening_date", nullable = false)
    private LocalDate openingDate;

    @Column(name = "included_in_consolidated", nullable = false)
    private boolean includedInConsolidated;

    @Column(name = "overdraft_allowed", nullable = false)
    private boolean overdraftAllowed;

    @Column(nullable = false)
    private boolean active;

    @Column(length = 500)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FinancialAccountEntity() {
    }

    public FinancialAccountEntity(long organisationId, Instant now) {
        this.organisationId = organisationId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    @Override
    public FinancialAccount toDomain(CurrencyUnit currency) {
        return new FinancialAccount(id, version, name, type, Money.of(openingBalance, currency), openingDate,
                includedInConsolidated, overdraftAllowed, active, notes);
    }

    @Override
    public void apply(FinancialAccount a, Instant now) {
        name = a.name();
        type = a.type();
        openingBalance = a.openingBalance().minor();
        openingDate = a.openingDate();
        includedInConsolidated = a.includedInConsolidated();
        overdraftAllowed = a.overdraftAllowed();
        active = a.active();
        notes = a.notes();
        updatedAt = now;
    }

    /** Opening date aligned on a new start date (account without movements, ADR SaaS-006 #3). */
    public void moveOpeningDate(LocalDate date, Instant now) {
        openingDate = date;
        updatedAt = now;
    }

    @Override
    public Long getId() { return id; }
    @Override
    public Long getOrganisationId() { return organisationId; }
    @Override
    public long getVersion() { return version; }
    public String getName() { return name; }
    public AccountType getType() { return type; }
    public long getOpeningBalance() { return openingBalance; }
    public LocalDate getOpeningDate() { return openingDate; }
    public boolean isIncludedInConsolidated() { return includedInConsolidated; }
    public boolean isOverdraftAllowed() { return overdraftAllowed; }
    public boolean isActive() { return active; }
}
