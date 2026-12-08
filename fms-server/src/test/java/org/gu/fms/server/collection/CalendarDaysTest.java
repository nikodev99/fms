package org.gu.fms.server.collection;

import org.gu.fms.domain.collection.CollectionCalendar;
import org.gu.fms.domain.collection.CollectionPolicy;
import org.gu.fms.domain.collection.DailyPoint;
import org.gu.fms.domain.collection.DaySituation;
import org.gu.fms.domain.driver.DriverAssignment;
import org.gu.fms.domain.finance.ClosingFrequency;
import org.gu.fms.domain.finance.OperationsSettings;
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

/** Expected and received of a driver's days for the calendar (desktop CollectionCalendarService.period). */
class CalendarDaysTest {

    private static final CurrencyUnit XAF = CurrencyUnit.XAF;
    private static final LocalDate MON = LocalDate.of(2026, 12, 7);
    private static final LocalDate SUN = LocalDate.of(2026, 12, 13);

    @Test
    void weekOfADriver() {
        Vehicle v = new Vehicle(1L, 0, "BZ 1", "Toyota", "Corolla", 1L, VehicleStatus.ACTIVE, null,
                MON.minusYears(1), null, null, null, null, null);
        DriverAssignment a = new DriverAssignment(1L, 0, 7L, 1L, DriverAssignment.AssignmentRole.PRIMARY, MON.minusMonths(1), null,
                Money.of(20_000, XAF), null);
        // start date on Tuesday: nothing expected on Monday; Wednesday exempted at the point; Sunday = rest day
        OperationsSettings ops = new OperationsSettings(MON.plusDays(1), ClosingFrequency.DAY);
        DailyPoint exempt = new DailyPoint(1L, 0, MON.plusDays(2), 7L, 1L, Money.of(0, XAF), Money.of(0, XAF),
                Money.of(0, XAF), DaySituation.EXEMPT, "panne", "x", Instant.EPOCH);
        List<CollectionCalendar.DayInput> days = CalendarDays.of(MON, SUN, List.of(a), Map.of(1L, v), ops,
                CollectionPolicy.DEFAULT, Map.of(MON.plusDays(2), exempt),
                Map.of(MON.plusDays(1), new CalendarDays.Received(20_000, 1), SUN, new CalendarDays.Received(5_000, 1)));
        assertEquals(7, days.size());
        assertEquals(0, days.get(0).expected());
        assertEquals(20_000, days.get(1).expected());
        assertEquals(20_000, days.get(1).received());
        assertEquals(0, days.get(2).expected());
        assertTrue(days.get(2).exempt());
        assertEquals(20_000, days.get(3).expected());
        assertEquals(0, days.get(6).expected());
        assertEquals(5_000, days.get(6).received());
        assertTrue(days.get(6).assigned());
        assertFalse(days.get(0).exempt());
    }
}
