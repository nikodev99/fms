package org.gu.fms.server.main.api;

import org.gu.fms.domain.maintenance.RepairAssessment;
import org.gu.fms.domain.vehicle.VehicleStatus;

/**
 * Accumulated repairs of a vehicle (non-cancelled interventions of nature REPAIR), compared with its threshold.
 * A management indicator, never an instruction to sell (instructions §4.1). The total is shown on every plan; the
 * threshold, the used share and the level only when the plan includes repair thresholds (Standard):
 * {@code thresholdEntitled} false → those three are null.
 *
 * @param usedPercent share of the threshold used, rounded down to the unit
 */
public record RepairView(long vehicleId, String registration, VehicleStatus vehicleStatus, Long purchasePrice,
                         long repairs, long total, Long threshold, Integer usedPercent, RepairAssessment.Level level,
                         boolean thresholdEntitled, String currency) {
}
