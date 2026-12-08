package org.gu.fms.server.collection.api;

import org.gu.fms.domain.collection.LedgerRubric;

import java.time.LocalDate;

/**
 * Body of POST /api/driver-accounts/{driverId}/adjustments (owner): debt noted, discount granted, shortage corrected.
 * Advances go through the treasury (payroll module), never here.
 *
 * @param amount signed minor units: + increases what the driver owes, - decreases it
 */
public record AdjustmentRequest(LocalDate date, LedgerRubric rubric, Long amount, String label) {
}
