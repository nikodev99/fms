package org.gu.fms.server.collection;

import org.gu.fms.domain.collection.DailyPoint;
import org.gu.fms.domain.driver.DriverAssignment;
import org.gu.fms.domain.driver.DriverAssignment.AssignmentRole;
import org.gu.fms.domain.vehicle.Vehicle;
import org.gu.fms.domain.vehicle.VehicleStatus;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Rows of a day's daily point (desktop DailyPointService.preview), pure: one row per driver concerned that day
 * (expected collection, collection received, or point already validated).
 * Nothing is expected on a rest day of the fleet, before the start date, nor from a vehicle before its service date;
 * a collection received always counts.
 */
final class DailyPointPlanner {

    /**
     * What the day holds.
     *
     * @param covered      the start date is chosen and reached
     * @param restDay      rest day of the fleet (collection policy)
     * @param assignments  assignments active that day
     * @param received     collections - credit notes dated that day, per driver
     * @param firstVehicle vehicle of the driver's first collection that day
     * @param done         points already validated that day, per driver
     */
    record Day(LocalDate date, boolean covered, boolean restDay, boolean isToday, List<DriverAssignment> assignments,
               Map<Long, Vehicle> vehicles, Map<Long, Long> received, Map<Long, Long> firstVehicle,
               Map<Long, DailyPoint> done) {
    }

    /**
     * @param plannedExpected    sum of the expected amounts of the driver's assignments (before any exemption)
     * @param vehicleUnavailable the vehicle is under maintenance, immobilised or unavailable today (exemption offered)
     * @param point              validated point; null while the driver is not pointed for the day
     */
    record Row(LocalDate date, long driverId, Long vehicleId, long plannedExpected, long received,
               boolean vehicleUnavailable, DailyPoint point) {

        boolean validated() {
            return point != null;
        }
    }

    private DailyPointPlanner() {
    }

    static List<Row> rows(Day d) {
        Map<Long, Long> expected = new LinkedHashMap<>();
        Map<Long, Long> vehicleOf = new LinkedHashMap<>();
        for (DriverAssignment a : d.assignments()) {
            if (!a.isActiveOn(d.date())) {
                continue;
            }
            Vehicle assigned = d.vehicles().get(a.vehicleId());
            boolean due = d.covered() && !d.restDay() && assigned != null && assigned.inServiceOn(d.date());
            expected.merge(a.driverId(), due ? a.expectedMinor() : 0L, Long::sum);
            if (a.role() == AssignmentRole.PRIMARY || !vehicleOf.containsKey(a.driverId())) {
                vehicleOf.put(a.driverId(), a.vehicleId());
            }
        }
        d.firstVehicle().forEach(vehicleOf::putIfAbsent);

        Set<Long> drivers = new LinkedHashSet<>();
        expected.forEach((driver, amount) -> {
            if (amount > 0) {
                drivers.add(driver);
            }
        });
        drivers.addAll(d.received().keySet());
        drivers.addAll(d.done().keySet());

        List<Row> rows = new ArrayList<>();
        for (Long driver : drivers) {
            DailyPoint point = d.done().get(driver);
            Long vehicleId = point != null && point.vehicleId() != null ? point.vehicleId() : vehicleOf.get(driver);
            Vehicle v = vehicleId == null ? null : d.vehicles().get(vehicleId);
            boolean unavailable = d.isToday() && v != null && (v.status() == VehicleStatus.UNDER_MAINTENANCE
                    || v.status() == VehicleStatus.IMMOBILISED || v.status() == VehicleStatus.TEMPORARILY_UNAVAILABLE);
            rows.add(new Row(d.date(), driver, vehicleId, expected.getOrDefault(driver, 0L),
                    d.received().getOrDefault(driver, 0L), unavailable, point));
        }
        return rows;
    }

    static int pending(Day d) {
        return (int) rows(d).stream().filter(r -> !r.validated()).count();
    }
}
