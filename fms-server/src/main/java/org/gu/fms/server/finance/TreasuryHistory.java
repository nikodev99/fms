package org.gu.fms.server.finance;

import org.gu.fms.server.collection.CollectionEntryRepository;
import org.gu.fms.server.collection.DailyPointRepository;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.platform.audit.AuditLog;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * What the treasury already holds, for Settings › Start and closings (desktop OperationsService): the start date is
 * frozen once a closing exists and can never move after the first recorded operation. Only repositories here, so
 * the settings service can use it without depending on the ledger.
 */
@Component
public class TreasuryHistory {

    private final FinancialAccountRepository accounts;
    private final FinancialTransactionRepository transactions;
    private final CashClosingRepository closings;
    private final CollectionEntryRepository collections;
    private final DailyPointRepository points;
    private final AuditLog audit;
    private final Clock clock;

    public TreasuryHistory(FinancialAccountRepository accounts, FinancialTransactionRepository transactions,
                           CashClosingRepository closings, CollectionEntryRepository collections,
                           DailyPointRepository points, AuditLog audit, Clock clock) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.closings = closings;
        this.collections = collections;
        this.points = points;
        this.audit = audit;
        this.clock = clock;
    }

    /** A closing exists (opening entries and loans settled before the start come with their modules). */
    public boolean closingsExist(OrganizationEntity org) {
        return closings.existsByOrganisationId(org.getId());
    }

    /** First date carried by a recorded operation (transaction, collection, daily point, closing), or null. */
    public LocalDate firstRecordDate(OrganizationEntity org) {
        long id = org.getId();
        return Stream.of(transactions.firstDate(id), closings.firstDate(id), collections.firstDate(id),
                        points.firstDate(id))
                .filter(Objects::nonNull)
                .min(Long::compare)
                .map(LocalDate::ofEpochDay)
                .orElse(null);
    }

    /**
     * New start date: an account without movements that opens after it is opened at the start date (the delivered
     * accounts are created before the owner chooses it). Its balance does not change.
     */
    @Transactional
    public void alignOpeningDates(OrganizationEntity org, LocalDate start) {
        Instant now = clock.instant();
        for (FinancialAccountEntity a : accounts.findByOrganisationIdOrderByIdAsc(org.getId())) {
            if (a.getOpeningDate().isAfter(start)
                    && !transactions.existsByOrganisationIdAndAccountId(org.getId(), a.getId())
                    && !closings.existsByOrganisationIdAndAccountId(org.getId(), a.getId())) {
                String previous = a.getOpeningDate().toString();
                a.moveOpeningDate(start, now);
                accounts.saveAndFlush(a);
                audit.updated("financial_account", a.getId(), Map.of("openingDate", previous),
                        Map.of("openingDate", start.toString()), "start date");
            }
        }
    }

    /** An amount is recorded in the treasury (Settings › Regional freezes the currency). */
    public boolean amountsRecorded(OrganizationEntity org) {
        return transactions.existsByOrganisationId(org.getId()) || accounts.anyOpeningBalance(org.getId());
    }
}
