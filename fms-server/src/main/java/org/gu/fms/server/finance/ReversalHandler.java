package org.gu.fms.server.finance;

import org.gu.fms.domain.finance.TransactionSource;
import org.gu.fms.server.org.OrganizationEntity;

import java.util.Set;

/**
 * Reversal, from the Transactions screen, of an entry produced by a module that must follow (desktop
 * ReversalHandler): a salary payment puts its payslip back to "validated", an advance leaves the driver account, an
 * instalment payment reverses the whole instalment. The handler checks its own rights.
 */
public interface ReversalHandler {

    Set<TransactionSource> sources();

    /** Reverses {@code original} (and what goes with it) today; returns the reversal of {@code original}. */
    FinancialTransactionEntity reverse(OrganizationEntity org, FinancialTransactionEntity original, String reason);
}
