package org.gu.fms.domain.report;

import org.gu.fms.domain.collection.CalendarState;
import org.gu.fms.domain.collection.CollectionCalendar;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class StandardReportsTest {

    // ------------------------------------------------------------------ vehicle profitability

    @Test
    void theTrueProfitDeductsRepairsSalariesAndFinancialChargesButNotThePrincipal() {
        VehicleProfitability.Row r = VehicleProfitability.of(new VehicleProfitability.Input(7, "BZ 300 A", 1_200_000,
                150_000, 300_000, 280_000, 45_000, 220_000, 2_500_000, 10_000_000L));
        assertEquals(425_000, r.profit(), "1 200 000 − 150 000 − 300 000 − 280 000 − 45 000");
        assertEquals(205_000, r.cash(), "the principal leaves the cash, not the result");
        assertEquals(3_542, r.marginBp());
        assertEquals(2_500, r.paybackBp(), "2 500 000 earned of 10 000 000 paid");
        assertNull(VehicleProfitability.of(new VehicleProfitability.Input(8, "X", 0, 0, 0, 0, 0, 0, 0, null)).marginBp());
    }

    @Test
    void aDriversCostIsSharedByHisCollectionsOnEachVehicle() {
        Map<Long, Map<Long, Long>> collections = new LinkedHashMap<>();
        collections.put(1L, Map.of(10L, 600_000L, 11L, 300_000L));     // primary on 10, night driver on 11
        collections.put(2L, Map.of(11L, 500_000L));
        collections.put(3L, Map.of());                                   // paid nothing: not shared
        Map<Long, Long> cost = new LinkedHashMap<>();
        cost.put(1L, 100_000L);
        cost.put(2L, 80_000L);
        cost.put(3L, 50_000L);
        Map<Long, Long> shares = VehicleProfitability.salaryShares(cost, collections);
        assertEquals(66_667, shares.get(10L), "100 000 × 2/3, the largest remainder takes the franc");
        assertEquals(33_333 + 80_000, shares.get(11L));
        assertEquals(180_000, shares.values().stream().mapToLong(Long::longValue).sum());
    }

    // ------------------------------------------------------------------ drivers

    private static CollectionCalendar.Cell cell(int day, long expected, long received, CalendarState state) {
        return new CollectionCalendar.Cell(LocalDate.of(2026, 12, day), expected, received, state);
    }

    @Test
    void regularityAndProjectionToTheEndOfThePeriod() {
        LocalDate today = LocalDate.of(2026, 12, 4);
        CollectionCalendar.DriverRow steady = new CollectionCalendar.DriverRow(1L, "BATANTOU Serge", List.of(
                cell(1, 10_000, 10_000, CalendarState.FULL), cell(2, 10_000, 10_000, CalendarState.FULL),
                cell(3, 10_000, 10_000, CalendarState.FULL), cell(4, 10_000, 0, CalendarState.PENDING),
                cell(5, 10_000, 0, CalendarState.NONE)), 30_000, 30_000, 0, 3, 0, 3, 10_000L, false);
        CollectionCalendar.DriverRow irregular = new CollectionCalendar.DriverRow(2L, "MOUKALA Jean", List.of(
                cell(1, 10_000, 10_000, CalendarState.FULL), cell(2, 10_000, 6_000, CalendarState.PARTIAL),
                cell(3, 10_000, 0, CalendarState.MISSED), cell(4, 0, 0, CalendarState.EXEMPT),
                cell(5, 10_000, 0, CalendarState.NONE), cell(6, 10_000, 0, CalendarState.NONE)),
                30_000, 16_000, 14_000, 3, 1, 2, 5_333L, true);
        List<DriverComparison.Row> rows = DriverComparison.compare(List.of(irregular, steady), today);
        DriverComparison.Row first = rows.get(0);
        assertEquals(1L, first.driverId());
        assertEquals(1, first.rank());
        assertEquals(10_000, first.regularityBp());
        assertEquals(50_000, first.projectedExpected(), "3 days judged + today + tomorrow");
        assertEquals(50_000, first.projectedReceived());
        DriverComparison.Row second = rows.get(1);
        assertEquals(3_333, second.regularityBp(), "1 full day of 3 judged; the exempt day does not count");
        assertEquals(1, second.exemptDays());
        assertEquals(50_000, second.projectedExpected());
        assertEquals(16_000 + 10_667, second.projectedReceived(), "20 000 planned × 16 000 / 30 000");
    }

    // ------------------------------------------------------------------ cash forecast

    @Test
    void theForecastChainsTheRestOfTheMonthAndTheNextOne() {
        CashForecast.Result r = CashForecast.forecast(500_000,
                new CashForecast.Period("2026-12", 1_000_000, 9_000, 600_000, 265_714, 200_000),
                new CashForecast.Period("2027-01", 2_000_000, 9_000, 650_000, 265_714, 400_000));
        assertEquals(900_000, r.current().collections());
        assertEquals(334_286, r.current().closing(), "500 000 + 900 000 − 1 065 714");
        assertEquals(1_800_000, r.next().collections());
        assertEquals(818_572, r.next().closing());
        assertEquals(CashForecast.Verdict.ENOUGH, r.verdict());
    }

    @Test
    void tightUnderTenPercentOfTheOutflowsAndShortBelowZero() {
        CashForecast.Period none = new CashForecast.Period("2026-12", 0, 10_000, 0, 0, 0);
        assertEquals(CashForecast.Verdict.TIGHT, CashForecast.forecast(1_000_000, none,
                new CashForecast.Period("2027-01", 1_000_000, 10_000, 1_950_000, 0, 0)).verdict());
        assertEquals(CashForecast.Verdict.SHORT, CashForecast.forecast(100_000, none,
                new CashForecast.Period("2027-01", 0, 10_000, 150_000, 0, 0)).verdict());
        assertEquals(1_000_000, CashForecast.expectedCollections(1_000_000, 12_000), "never more than planned");
    }
}
