package org.gu.fms.server.collection.api;

import org.gu.fms.domain.collection.DaySituation;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A driver in a day's daily point: what was planned, what he paid and, once validated, the point itself (frozen).
 *
 * @param plannedExpected    sum of his assignments' expected amounts (nothing on a rest day, before the start date or
 *                           the vehicle's service date)
 * @param vehicleUnavailable his vehicle is under maintenance, immobilised or unavailable today: exemption offered
 * @param expected           expected amount retained (validated point), or the planned one
 * @param difference         received - expected (negative = shortage, carried to his account)
 */
public record PointRowView(LocalDate date, long driverId, String driverName, Long vehicleId, String registration,
                           long plannedExpected, long received, boolean vehicleUnavailable, boolean validated,
                           long expected, long difference, DaySituation situation, String reason, String validatedBy,
                           Instant validatedAt) {
}
