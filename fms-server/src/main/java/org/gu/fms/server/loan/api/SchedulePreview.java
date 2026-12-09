package org.gu.fms.server.loan.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Schedule of terms being typed (nothing recorded). {@code impliedRate}: real annual rate when the bank's prevails. */
public record SchedulePreview(long annuity, long insurance, long instalment, long lastInstalment, long totalInterest,
                              long totalInsurance, long totalPaid, BigDecimal impliedRate, List<Line> lines,
                              String currency) {

    public record Line(int seq, LocalDate dueDate, long principal, long interest, long insurance, long total,
                       long balanceAfter) {
    }
}
