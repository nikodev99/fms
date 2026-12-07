package org.gu.fms.server.payroll.api;

import org.gu.fms.domain.payroll.ContributionGroup;
import org.gu.fms.domain.payroll.ContributionPayer;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PayrollContributionView(
        long id, long version, String code, String name, ContributionGroup group,
        ContributionPayer payer, BigDecimal rate, Long monthlyCeiling, Long monthlyFloor,
        boolean enabled, LocalDate effectiveFrom, String legalSource, boolean verified
) {
}
