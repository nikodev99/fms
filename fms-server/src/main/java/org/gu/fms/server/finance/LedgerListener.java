package org.gu.fms.server.finance;

import org.gu.fms.server.org.OrganizationEntity;

/**
 * Told by the {@link Ledger} of every entry posted and of every reversal, in the same transaction (the funds of ADR
 * SaaS-009 follow the outflows). A refusal rolls the posting back.
 */
public interface LedgerListener {

    void posted(OrganizationEntity org, FinancialTransactionEntity entry);

    void reversed(OrganizationEntity org, FinancialTransactionEntity original, FinancialTransactionEntity reversal);
}
