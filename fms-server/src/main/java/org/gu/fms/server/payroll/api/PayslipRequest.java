package org.gu.fms.server.payroll.api;

/**
 * Changes of a draft: adjustment of the gross (with its reason) and recoveries. A recovery can only be lowered from
 * the proposal, with a note; null recoveries keep the proposal.
 */
public record PayslipRequest(Long version, Long adjustment, String adjustmentReason, Long advanceRecovered,
                             Long shortageRecovered, Long otherDebtRecovered, String recoveryNote) {
}
