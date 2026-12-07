package org.gu.fms.server.payroll.api;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ItsBandView(long id, long version, LocalDate effectiveFrom, Long upTo, BigDecimal rate, Long fixedAmount) {
}
