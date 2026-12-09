package org.gu.fms.server.payroll;

import org.gu.fms.domain.finance.TransactionSource;
import org.gu.fms.server.finance.FinancialTransactionEntity;
import org.gu.fms.server.finance.ReversalHandler;
import org.gu.fms.server.org.OrganizationEntity;
import org.springframework.stereotype.Component;

import java.util.Set;

/** Reversing a salary payment from the Transactions screen puts the payslip back to "validated". */
@Component
public class PayrollReversals implements ReversalHandler {

    private final PayrollService payroll;

    public PayrollReversals(PayrollService payroll) {
        this.payroll = payroll;
    }

    @Override
    public Set<TransactionSource> sources() {
        return Set.of(TransactionSource.PAYROLL);
    }

    @Override
    public FinancialTransactionEntity reverse(OrganizationEntity org, FinancialTransactionEntity original, String reason) {
        return payroll.reversePayment(org, original.getSourceId(), reason);
    }
}
