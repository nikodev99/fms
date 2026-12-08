package org.gu.fms.server.collection;

import org.gu.fms.domain.collection.CollectionCalendar;
import org.gu.fms.domain.collection.CollectionPolicy;
import org.gu.fms.domain.collection.DailyPoint;
import org.gu.fms.domain.collection.DaySituation;
import org.gu.fms.domain.driver.DriverAssignment;
import org.gu.fms.domain.finance.OperationsSettings;
import org.gu.fms.domain.vehicle.Vehicle;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Days of one driver for the collection calendar (desktop CollectionCalendarService), pure. Expected of a day: the
 * validated point's (frozen) if any, else the sum of his assignments' expected amounts; nothing before the start date,
 * from a vehicle before its service date, or on a rest day of the fleet. A collection received always counts.
 */
final class CalendarDays {

    /** Received and number of collections of a driver on a day. */
    record Received(long amount, int entries) {
    }

    private CalendarDays() {
    }

    static List<CollectionCalendar.DayInput> of(LocalDate from, LocalDate to, List<DriverAssignment> own,
                                                Map<Long, Vehicle> vehicles, OperationsSettings ops,
                                                CollectionPolicy policy, Map<LocalDate, DailyPoint> points,
                                                Map<LocalDate, Received> received) {
        List<CollectionCalendar.DayInput> days = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            boolean assigned = false;
            long planned = 0;
            for (DriverAssignment a : own) {
                if (a.isActiveOn(d)) {
                    assigned = true;
                    Vehicle v = vehicles.get(a.vehicleId());
                    if (ops.covers(d) && v != null && v.inServiceOn(d)) {
                        planned += a.expectedMinor();
                    }
                }
            }
            if (policy.isRestDay(d)) {
                planned = 0;
            }
            DailyPoint p = points.get(d);
            long expected = p != null ? p.expected().minor() : planned;
            boolean exempt = p != null && p.situation() == DaySituation.EXEMPT;
            Received r = received.get(d);
            days.add(new CollectionCalendar.DayInput(d, expected, r == null ? 0 : r.amount(), assigned, exempt,
                    r == null ? 0 : r.entries()));
        }
        return days;
    }
}
