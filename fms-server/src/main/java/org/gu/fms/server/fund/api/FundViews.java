package org.gu.fms.server.fund.api;

import org.gu.fms.domain.allocation.AllocationBasis;
import org.gu.fms.domain.allocation.AllocationPurpose;
import org.gu.fms.domain.fund.DistributionMode;
import org.gu.fms.domain.fund.FundEntryKind;
import org.gu.fms.domain.fund.FundKind;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Envelopes (GL) of ADR SaaS-009 / SaaS-010; amounts in minor units of {@code currency}. */
public final class FundViews {

    private FundViews() {
    }

    /**
     * Access to the envelopes page (ADR SaaS-011 §4): {@code enabled} with {@code fund_accounting}; otherwise
     * {@code history} says whether the organisation used them before (then readable, frozen, the latest movement on
     * {@code frozenOn}, null without any); without history the page is locked.
     */
    public record FundsStatus(boolean enabled, boolean history, LocalDate frozenOn) {
    }

    /**
     * @param enabled      the plan has {@code fund_accounting}; false: the history only (nothing shared out nor followed)
     * @param loansEnabled the plan has {@code advanced_loans} (an envelope per loan)
     * @param ownerNumber  GL number of the owner's (not a row): 10400
     * @param consolidated consolidated cash today (active accounts included in it)
     * @param reserved     held by the envelopes (sum of their balances)
     * @param owner        the owner's: consolidated − reserved, what he may withdraw
     * @param backlog      still owed to the envelopes and not received yet ("reste à constituer")
     * @param plan         what should be set aside for the month (every plan; the only view of Basic)
     * @param categories   categories of outflows and the envelope that pays them by default (null = the owner's)
     */
    public record FundsView(boolean enabled, boolean loansEnabled, String month, String ownerNumber, long consolidated,
                            long reserved,
                            long owner, long backlog, List<FundView> funds, List<PlanLine> plan,
                            List<CategoryLink> categories, String currency) {
    }

    /**
     * An envelope with its balance today and its movements of the month: owed (dues created), allocated (received
     * from the collections), spent (outflows paid, reversals deducted), transferred (by the owner, + in, − out),
     * regularised (payslips: withholdings and surpluses given back); {@code backlog}: owed and not received yet;
     * {@code parts}: the loans of the Emprunts GL, each with its own figures (empty for the other GLs).
     */
    public record FundView(long id, FundKind kind, String number, String name, boolean active, Long allocationRuleId,
                           AllocationBasis basis, AllocationPurpose purpose, long balance, long owed,
                           long allocated, long spent, long transferred, long regularised, long backlog,
                           boolean negative, List<Long> categoryIds, List<FundPart> parts) {
    }

    /**
     * A loan inside the Emprunts GL (ADR SaaS-012): owed, allocated and spent this month, its balance (what the GL
     * holds for it; the owner's transfers to the GL carry no loan) and what is still owed for it.
     */
    public record FundPart(long loanId, String label, long owed, long allocated, long spent, long balance,
                           long backlog) {
    }

    /**
     * A line of the month's plan: what an envelope should receive this month.
     *
     * @param kind  PAYROLL, TAX, LOAN or PROVISION
     * @param basis text key of how it is computed
     */
    public record PlanLine(String kind, String name, long amount, String basis) {
    }

    public record CategoryLink(long id, String name, Long fundId) {
    }

    /** A movement; {@code peerName}: the other envelope of a transfer, {@code withOwner}: the other side is the owner. */
    public record EntryView(long id, LocalDate date, FundEntryKind kind, long amount, String basis, String label,
                            Long transactionId, String peerName, boolean withOwner, String createdBy,
                            Instant createdAt) {
    }

    /**
     * A line of the gaps register (information only): what an envelope received for a payslip (estimated) against the
     * payslip; {@code gap} = actual − estimated (+: still owed, −: given back to the owner). {@code cancelled}: the
     * line of a cancelled payslip, taken back.
     */
    public record GapView(long id, long payslipId, String payeeName, String period, long fundId, String fundName,
                          long estimated, long actual, long gap, long withheld, boolean cancelled,
                          Instant createdAt) {
    }

    /**
     * Daily cash page (Standard): where the day's collections go. {@code allocated}: the validated part (written);
     * {@code pending}: what the collections not validated yet would give if validated now (nothing written);
     * {@code mode}: how the collections are shared out (ADR SaaS-014) — with DAY_DUES, what stays owed is not
     * carried.
     */
    public record DayView(LocalDate date, long validatedReceived, long pendingReceived, List<DayFund> funds,
                          List<DayDriver> drivers, long backlogBefore,
                          DistributionMode mode, String currency) {
    }

    /**
     * A GL of the day; {@code fundId} null = the owner's. {@code owed}: what the GL needs from the day (the validated
     * part, plus its dues still not received before the collections waiting: days before, today's fixed share, the
     * commissions and % of the collections waiting) = {@code allocated + pending + remaining}; {@code remaining}: still
     * owed once the collections waiting are shared out (carried to the next ones). {@code parts}: the loans of the
     * Emprunts GL.
     */
    public record DayFund(Long fundId, String number, String name, FundKind kind, long owed, long allocated,
                          long pending, long remaining, List<DayPart> parts) {
    }

    /** A loan of the Emprunts GL in the day (same figures as {@link DayFund}). */
    public record DayPart(long loanId, String label, long owed, long allocated, long pending, long remaining) {
    }

    /**
     * A driver of the day: his collection paid first his commission (payroll) and its employer charges (tax), the rest
     * goes to his vehicle then to the common pot.
     */
    public record DayDriver(long driverId, String name, long received, boolean validated, long payroll, long tax,
                            long rest) {
    }

    /** {@code fromFundId} / {@code toFundId} null = the owner's. */
    public record TransferRequest(Long fromFundId, Long toFundId, Long amount, String label) {
    }

    public record CategoriesRequest(List<Long> categoryIds) {
    }

    /** The envelope that pays a category of outflows by default; null = the owner's. */
    public record CoverRequest(Long fundId) {
    }
}
