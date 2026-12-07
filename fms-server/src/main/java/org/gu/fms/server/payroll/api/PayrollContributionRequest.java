package org.gu.fms.server.payroll.api;

import org.gu.fms.domain.payroll.ContributionGroup;
import org.gu.fms.domain.payroll.ContributionPayer;
import org.gu.fms.server.platform.crud.VersionedRequest;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Body of POST /api/payroll-contributions and PUT /api/payroll-contributions/{id}.
 *
 * @param rate           percent, two decimals at most (10.03 = 10,03 %)
 * @param monthlyCeiling minor units; null = no ceiling
 * @param monthlyFloor   minor units; null = from the first franc
 * @param enabled        applied in payroll (default true)
 * @param verified       true only after a check on an official text (default false)
 */
public record PayrollContributionRequest(Long version, String code, String name, ContributionGroup group,
                                         ContributionPayer payer, BigDecimal rate, Long monthlyCeiling,
                                         Long monthlyFloor, Boolean enabled, LocalDate effectiveFrom,
                                         String legalSource, Boolean verified) implements VersionedRequest {
}
