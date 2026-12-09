package org.gu.fms.server.finance;

import org.gu.fms.domain.loan.InstalmentStatus;
import org.gu.fms.domain.payroll.PayslipStatus;
import org.gu.fms.server.collection.CollectionEntryRepository;
import org.gu.fms.server.collection.DailyPointRepository;
import org.gu.fms.server.loan.LoanInstalmentRepository;
import org.gu.fms.server.loan.LoanRepository;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.payroll.PayslipRepository;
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
 * What the treasury, the payroll and the loans already hold, for Settings › Start and closings (desktop
 * OperationsService): the start date is frozen once a closing, an opening entry or a payslip exists, and can never
 * move after the first recorded operation. Only repositories here, so
 * the settings service can use it without depending on the ledger.
 */
@Component
public class TreasuryHistory {

    private final FinancialAccountRepository accounts;
    private final FinancialTransactionRepository transactions;
    private final CashClosingRepository closings;
    private final CollectionEntryRepository collections;
    private final DailyPointRepository points;
    private final PayslipRepository payslips;
    private final LoanRepository loans;
    private final LoanInstalmentRepository instalments;
    private final AuditLog audit;
    private final Clock clock;

    public TreasuryHistory(FinancialAccountRepository accounts, FinancialTransactionRepository transactions,
                           CashClosingRepository closings, CollectionEntryRepository collections,
                           DailyPointRepository points, PayslipRepository payslips, LoanRepository loans,
                           LoanInstalmentRepository instalments, AuditLog audit, Clock clock) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.closings = closings;
        this.collections = collections;
        this.points = points;
        this.payslips = payslips;
        this.loans = loans;
        this.instalments = instalments;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * The start date is frozen: a closing exists, an instalment was taken over as settled before the start (opening
     * entry), or a payslip exists (its month depends on the start date). Desktop {@code startLocked}.
     */
    public boolean startLocked(OrganizationEntity org) {
        long id = org.getId();
        return closings.existsByOrganisationId(id)
                || instalments.existsByOrganisationIdAndStatus(id, InstalmentStatus.SETTLED_BEFORE_START)
                || payslips.existsByOrganisationIdAndStatusNot(id, PayslipStatus.CANCELLED);
    }

    /**
     * First date carried by a recorded operation (transaction, collection, daily point, closing, first day of a
     * payslip's month), or null.
     */
    public LocalDate firstRecordDate(OrganizationEntity org) {
        long id = org.getId();
        return Stream.of(transactions.firstDate(id), closings.firstDate(id), collections.firstDate(id),
                        points.firstDate(id), payslips.firstPeriod(id))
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

    /** An amount is recorded in the treasury, a payslip or a loan (Settings › Regional freezes the currency). */
    public boolean amountsRecorded(OrganizationEntity org) {
        long id = org.getId();
        return transactions.existsByOrganisationId(id) || accounts.anyOpeningBalance(id)
                || payslips.existsByOrganisationId(id) || loans.existsByOrganisationId(id);
    }
}