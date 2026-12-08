package org.gu.fms.server.collection;

import org.gu.fms.domain.collection.DailyPoint;
import org.gu.fms.domain.collection.DaySituation;
import org.gu.fms.domain.driver.DriverAssignment;
import org.gu.fms.domain.driver.DriverAssignment.AssignmentRole;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.domain.vehicle.Vehicle;
import org.gu.fms.domain.vehicle.VehicleStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Who is in a day's daily point and what is expected of him (desktop DailyPointService.preview). */
class DailyPointPlannerTest {

    private static final CurrencyUnit XAF = CurrencyUnit.XAF;
    private static final LocalDate DAY = LocalDate.of(2026, 12, 8);

    private static Vehicle vehicle(long id, VehicleStatus status, LocalDate serviceDate) {
        return new Vehicle(id, 0, "BZ " + id, "Toyota", "Corolla", 1L, status, null, serviceDate, null, null, null,
                null, null);
    }

    private static DriverAssignment assignment(long driver, long vehicle, AssignmentRole role, long expected) {
        return new DriverAssignment((long) (driver * 10 + vehicle), 0, driver, vehicle, role, DAY.minusMonths(1), null,
                Money.of(expected, XAF), null);
    }

    private static DailyPointPlanner.Day day(boolean covered, boolean rest, boolean today, List<DriverAssignment> a,
                                             Map<Long, Long> received, Map<Long, DailyPoint> done) {
        Map<Long, Vehicle> vehicles = Map.of(1L, vehicle(1, VehicleStatus.ACTIVE, DAY.minusYears(1)),
                2L, vehicle(2, VehicleStatus.IMMOBILISED, DAY.minusYears(1)),
                3L, vehicle(3, VehicleStatus.ACTIVE, DAY.plusDays(1)));
        return new DailyPointPlanner.Day(DAY, covered, rest, today, a, vehicles, received, Map.of(), done);
    }

    @Test
    void expectedIsTheSumOfTheDriversAssignments() {
        List<DailyPointPlanner.Row> rows = DailyPointPlanner.rows(day(true, false, true,
                List.of(assignment(7, 1, AssignmentRole.PRIMARY, 20_000), assignment(7, 2, AssignmentRole.NIGHT, 8_000)),
                Map.of(7L, 15_000L), Map.of()));
        DailyPointPlanner.Row r = rows.getFirst();
        assertEquals(1, rows.size());
        assertEquals(28_000, r.plannedExpected());
        assertEquals(15_000, r.received());
        assertEquals(1L, r.vehicleId());
        assertFalse(r.vehicleUnavailable());
    }

    @Test
    void nothingExpectedOnARestDayBeforeTheStartOrBeforeTheServiceDate() {
        List<DriverAssignment> a = List.of(assignment(7, 1, AssignmentRole.PRIMARY, 20_000));
        assertTrue(DailyPointPlanner.rows(day(true, true, false, a, Map.of(), Map.of())).isEmpty());
        assertTrue(DailyPointPlanner.rows(day(false, false, false, a, Map.of(), Map.of())).isEmpty());
        assertTrue(DailyPointPlanner.rows(day(true, false, false,
                List.of(assignment(8, 3, AssignmentRole.PRIMARY, 20_000)), Map.of(), Map.of())).isEmpty());
    }

    @Test
    void aCollectionReceivedAlwaysCountsEvenOnARestDay() {
        List<DailyPointPlanner.Row> rows = DailyPointPlanner.rows(day(true, true, false,
                List.of(assignment(7, 1, AssignmentRole.PRIMARY, 20_000)), Map.of(7L, 5_000L), Map.of()));
        assertEquals(1, rows.size());
        assertEquals(0, rows.getFirst().plannedExpected());
        assertEquals(5_000, rows.getFirst().received());
    }

    @Test
    void unavailableVehicleSuggestsAnExemptionToday() {
        List<DailyPointPlanner.Row> rows = DailyPointPlanner.rows(day(true, false, true,
                List.of(assignment(9, 2, AssignmentRole.PRIMARY, 20_000)), Map.of(), Map.of()));
        assertTrue(rows.get(0).vehicleUnavailable());
    }

    @Test
    void pointedDriversStayAndAreNotPending() {
        DailyPoint done = new DailyPoint(1L, 0, DAY, 7L, 1L, Money.of(20_000, XAF), Money.of(20_000, XAF),
                Money.of(0, XAF), DaySituation.NORMAL, null, "x", Instant.EPOCH);
        DailyPointPlanner.Day d = day(true, false, false, List.of(assignment(7, 1, AssignmentRole.PRIMARY, 20_000),
                assignment(8, 1, AssignmentRole.REPLACEMENT, 5_000)), Map.of(), Map.of(7L, done));
        assertEquals(2, DailyPointPlanner.rows(d).size());
        assertEquals(1, DailyPointPlanner.pending(d));
    }
}
