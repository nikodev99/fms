package org.gu.fms.server.fund.api;

import org.gu.fms.domain.allocation.AllocationBasis;
import org.gu.fms.domain.allocation.AllocationPurpose;
import org.gu.fms.domain.fund.FundEntryKind;
import org.gu.fms.domain.fund.FundKind;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Funds (GL) of ADR SaaS-009; amounts in minor units of {@code currency}. */
public final class FundViews {

    private FundViews() {
    }

    /**
     * @param enabled      the plan has {@code fund_accounting}; false: the history only (nothing shared out nor followed)
     * @param loansEnabled the plan has {@code advanced_loans} (a fund per loan)
     * @param consolidated consolidated cash today (active accounts included in it)
     * @param reserved     held by the funds (sum of their balances)
     * @param owner        the owner's fund: consolidated − reserved, what he may withdraw
     * @param categories   categories of outflows and the fund that pays them by default (null = the owner's)
     */
    public record FundsView(boolean enabled, boolean loansEnabled, String month, long consolidated, long reserved,
                            long owner, List<FundView> funds, List<CategoryLink> categories, String currency) {
    }

    /**
     * A fund with its balance today and its movements of the month: allocated (shared out), spent (outflows paid,
     * reversals deducted), transferred (+ in, − out).
     */
    public record FundView(long id, FundKind kind, String name, boolean active, Long allocationRuleId,
                           AllocationBasis basis, AllocationPurpose purpose, Long loanId, long balance, long allocated,
                           long spent, long transferred, boolean negative, List<Long> categoryIds) {
    }

    public record CategoryLink(long id, String name, Long fundId) {
    }

    /** A movement; {@code peerName}: the other fund of a transfer, {@code withOwner}: the other side is the owner. */
    public record EntryView(long id, LocalDate date, FundEntryKind kind, long amount, String basis, String label,
                            Long transactionId, String peerName, boolean withOwner, String createdBy,
                            Instant createdAt) {
    }

    /** {@code fromFundId} / {@code toFundId} null = the owner's fund. */
    public record TransferRequest(Long fromFundId, Long toFundId, Long amount, String label) {
    }

    public record CategoriesRequest(List<Long> categoryIds) {
    }
}
