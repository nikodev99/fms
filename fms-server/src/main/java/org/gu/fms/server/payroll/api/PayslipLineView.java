package org.gu.fms.server.payroll.api;

import org.gu.fms.domain.payroll.ContributionGroup;
import org.gu.fms.domain.payroll.ContributionPayer;

/** A contribution line of a payslip, as copied when it was computed. */
public record PayslipLineView(String code, String name, ContributionGroup group, ContributionPayer payer, long base,
                              long rateBp, long amount) {
}
