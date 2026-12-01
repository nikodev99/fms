package org.gu.fms.server.vehicle;

import org.gu.fms.domain.vehicle.VehicleStatus;

import java.util.EnumSet;
import java.util.Set;

/**
 * Which vehicles count toward the plan's "active vehicles" limit (SaaS only; Excel and Desktop have no cap).
 * <p>
 * Counted: every vehicle still in the fleet — ACTIVE, UNDER_MAINTENANCE, TEMPORARILY_UNAVAILABLE, IMMOBILISED.
 * Not counted: SOLD and INACTIVE (left the fleet, kept for history).
 * Counting only ACTIVE would let an owner keep vehicles "under maintenance" to exceed the plan.
 * DECISION TO CONFIRM (ADR SaaS-001).
 */
public final class VehicleFleetRules {

    public static final Set<VehicleStatus> NOT_COUNTED = EnumSet.of(VehicleStatus.SOLD, VehicleStatus.INACTIVE);

    private VehicleFleetRules() {
    }

    public static boolean countsTowardLimit(VehicleStatus status) {
        return status != null && !NOT_COUNTED.contains(status);
    }
}
