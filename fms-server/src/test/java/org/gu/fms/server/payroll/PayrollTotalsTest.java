package org.gu.fms.server.payroll;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.driver.PayScheme;
import org.gu.fms.domain.payroll.PayslipStatus;
import org.gu.fms.server.payroll.api.PayrollView;
import org.gu.fms.server.payroll.api.PayslipView;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Totals of a payroll month: cancelled payslips count for nothing; validated ones are what is left to pay. */
class PayrollTotalsTest {

    private static PayslipView slip(PayslipStatus status, long gross, long net, long recovered, long employer) {
        return new PayslipView(1L, 0, "2026-11", 1L, null, "Driver", null, PayScheme.FIXED, null, gross, 30, 30, 0, gross, 0, 0, null,
                gross, 0, 0, BigDecimal.ONE, net + recovered, recovered, 0, 0, null, net, employer, gross + employer,
                status, null, null, null, null, null, null, null, null, List.of(), null, null, null,
                new PayslipView.DebtsView(0, 0, 0), List.of(), "XAF");
    }

    @Test
    void totalsSkipCancelledPayslips() {
        PayrollView.Totals t = PayrollService.totals(List.of(
                slip(PayslipStatus.DRAFT, 100_000, 90_000, 10_000, 20_000),
                slip(PayslipStatus.VALIDATED, 200_000, 200_000, 0, 40_000),
                slip(PayslipStatus.PAID, 150_000, 150_000, 0, 30_000),
                slip(PayslipStatus.CANCELLED, 999_000, 999_000, 0, 1)));
        assertEquals(1, t.drafts());
        assertEquals(1, t.validated());
        assertEquals(1, t.paid());
        assertEquals(1, t.cancelled());
        assertEquals(450_000, t.gross());
        assertEquals(10_000, t.recoveries());
        assertEquals(440_000, t.netPayable());
        assertEquals(90_000, t.employerCharges());
        assertEquals(540_000, t.employerCost());
        assertEquals(150_000, t.paidAmount());
        assertEquals(200_000, t.toPay());
    }

    @Test
    void monthIsYearDashMonth() {
        assertEquals(YearMonth.of(2026, 12), PayrollService.month("period", "2026-12"));
        assertThrows(ValidationException.class, () -> PayrollService.month("period", "12/2026"));
        assertThrows(ValidationException.class, () -> PayrollService.month("period", " "));
    }
}
