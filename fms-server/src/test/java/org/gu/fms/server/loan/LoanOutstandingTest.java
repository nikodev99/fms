package org.gu.fms.server.loan;

import java.time.LocalDate;
import java.util.List;

import org.gu.fms.domain.loan.InstalmentStatus;
import org.gu.fms.domain.loan.LoanInstalment;
import org.gu.fms.domain.loan.LoanStatus;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Principal still owed: the instalments paid in FMS and those settled before the start both repay principal. */
class LoanOutstandingTest {

    private static LoanInstalment instalment(int seq, long principal, InstalmentStatus status) {
        Money p = Money.of(principal, CurrencyUnit.XAF);
        Money zero = Money.zero(CurrencyUnit.XAF);
        return new LoanInstalment((long) seq, 0, 1L, seq, LocalDate.of(2026, seq, 5), p, zero, zero, p, zero, status,
                null, null, null, null, null);
    }

    private final List<LoanInstalment> schedule = List.of(
            instalment(1, 100_000, InstalmentStatus.SETTLED_BEFORE_START),
            instalment(2, 100_000, InstalmentStatus.PAID),
            instalment(3, 100_000, InstalmentStatus.DUE),
            instalment(4, 100_000, InstalmentStatus.DUE));

    @Test
    void activeLoanOwesTheUnpaidPrincipal() {
        assertEquals(200_000, LoanService.outstanding(LoanStatus.ACTIVE, 400_000, schedule));
    }

    @Test
    void repaidOrCancelledLoanOwesNothing() {
        assertEquals(0, LoanService.outstanding(LoanStatus.REPAID, 400_000, schedule));
        assertEquals(0, LoanService.outstanding(LoanStatus.CANCELLED, 400_000, schedule));
    }
}
