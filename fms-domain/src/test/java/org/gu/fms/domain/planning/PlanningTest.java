package org.gu.fms.domain.planning;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Collections;
import java.util.List;

import org.gu.fms.domain.common.Percent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Premium planning (ADR SaaS-013): every expected value computed by hand or in Python (decimal). */
class PlanningTest {

    private static final List<CashProjection.Month> MONTHS = List.of(
            new CashProjection.Month("2027-01", 2_000_000, 500_000, 600_000, 300_000),
            new CashProjection.Month("2027-02", 1_000_000, 500_000, 600_000, 1_200_000));

    @Test
    void theBaseScenarioKeepsTheFiguresAndFindsNoShortfall() {
        CashProjection.Result r = CashProjection.project(1_000_000, MONTHS, Scenario.BASE.defaults());
        assertEquals(600_000, r.rows().get(0).net());
        assertEquals(1_600_000, r.rows().get(0).closing());
        assertEquals(-1_300_000, r.rows().get(1).net());
        assertEquals(300_000, r.closing());
        assertEquals(300_000, r.minimum());
        assertNull(r.firstNegative());
    }

    @Test
    void thePrudentScenarioCollectsLessSpendsMoreAndShowsTheFirstShortMonth() {
        // collections × 85 %, operating × 110 %; salaries and instalments unchanged
        CashProjection.Result r = CashProjection.project(1_000_000, MONTHS, Scenario.PRUDENT.defaults());
        assertEquals(1_700_000, r.rows().get(0).collections());
        assertEquals(660_000, r.rows().get(0).operating());
        assertEquals(500_000, r.rows().get(0).salaries());
        assertEquals(1_240_000, r.rows().get(0).closing());
        assertEquals(850_000, r.rows().get(1).collections());
        assertEquals(-270_000, r.closing());
        assertEquals(-270_000, r.minimum());
        assertEquals("2027-02", r.firstNegative());
    }

    @Test
    void breakEvenRoiAndPaybackOfAVehicle() {
        // 3 months, 75 worked days, 2 250 000 collected (30 000 a day), 30 % commission
        VehicleEconomics.Row r = VehicleEconomics.of(new VehicleEconomics.Input(1, "AB-123", 3, 75, 2_250_000,
                300_000, 150_000, 900_000, 90_000, 360_000, 3_000, 3_000_000, 12, 6_000_000L, 900_000, 800_000L));
        assertEquals(675_000, r.variableDriverCost());
        // 300 000 + 150 000 + (900 000 − 675 000) + 90 000
        assertEquals(765_000, r.fixedCosts());
        // 765 000 ÷ (75 × 0.70) = 14 571.43 → 14 572 (rounded up: a minimum)
        assertEquals(14_572L, r.breakEvenDaily());
        // (765 000 + 360 000) ÷ 52.5 = 21 428.57 → 21 429
        assertEquals(21_429L, r.cashBreakEvenDaily());
        assertEquals(30_000L, r.averageDaily());
        assertEquals(new BigDecimal("25.0"), r.daysPerMonth());
        // (2 250 000 − 300 000 − 150 000 − 900 000 − 90 000) ÷ 3
        assertEquals(270_000, r.monthlyProfit());
        // before financing: (810 000 + 90 000) ÷ 3
        assertEquals(300_000, r.monthlyContribution());
        assertEquals(5_000L, r.roiBp());
        assertEquals(5_000L, r.annualRoiBp());
        assertFalse(r.recovered());
        // (6 000 000 − 3 000 000) ÷ 270 000 = 11.1 → 12 months
        assertEquals(12L, r.monthsToPayback());
        assertEquals(List.of(VehicleEconomics.Signal.REPAIR_THRESHOLD), r.signals());
    }

    @Test
    void aVehicleWithoutCollectionsHasNoBreakEvenAndNeverPaysBack() {
        VehicleEconomics.Row r = VehicleEconomics.of(new VehicleEconomics.Input(2, "CD-456", 3, 0, 0, 100_000, 0, 0,
                0, 0, null, -100_000, 3, 5_000_000L, 0, null));
        assertNull(r.breakEvenDaily());
        assertNull(r.averageDaily());
        assertEquals(-33_333, r.monthlyProfit());
        assertEquals(-200L, r.roiBp());
        assertEquals(-800L, r.annualRoiBp());
        assertNull(r.monthsToPayback());
        assertEquals(List.of(VehicleEconomics.Signal.LOSS_MAKING, VehicleEconomics.Signal.NO_PAYBACK), r.signals());
    }

    @Test
    void aVehicleBelowItsBreakEvenIsFlagged() {
        // 20 days × 10 000; fixed 300 000 → break-even 15 000 a day, no commission
        VehicleEconomics.Row r = VehicleEconomics.of(new VehicleEconomics.Input(3, "EF-789", 1, 20, 200_000, 300_000,
                0, 0, 0, 0, null, 0, 1, null, 0, null));
        assertEquals(15_000L, r.breakEvenDaily());
        assertNull(r.roiBp());
        assertEquals(List.of(VehicleEconomics.Signal.LOSS_MAKING, VehicleEconomics.Signal.BELOW_BREAK_EVEN),
                r.signals());
    }

    @Test
    void financingIncludesFeesAndInsuranceInTheEffectiveRate() {
        // 10 000 000 at 12 % over 12 months, 320 000 withheld: Python schedule 888 488 × 11 + 888 485,
        // interest 661 853; monthly IRR on 9 680 000 received 1.51854 % → 19.82 % a year
        FinancingAnalysis.Result r = FinancingAnalysis.analyse(new FinancingAnalysis.Offer("Banque A", 10_000_000,
                Percent.of("12"), 12, 320_000, 0), 1_000_000L);
        assertEquals(888_488, r.monthlyPayment());
        assertEquals(9_680_000, r.received());
        assertEquals(661_853, r.totalInterest());
        assertEquals(10_661_853, r.totalPaid());
        assertEquals(981_853, r.costOfCredit());
        assertEquals(new BigDecimal("19.82"), r.effectiveAnnualRate());
        assertEquals(11_255L, r.coverageBp());
        assertEquals(111_512L, r.monthlyMargin());
    }

    @Test
    void aZeroRateOfferWithoutFeesCostsNothing() {
        FinancingAnalysis.Result r = FinancingAnalysis.analyse(new FinancingAnalysis.Offer("Fournisseur", 1_200_000,
                Percent.ZERO, 12, 0, 0), null);
        assertEquals(100_000, r.monthlyPayment());
        assertEquals(0, r.costOfCredit());
        assertEquals(new BigDecimal("0.00"), r.effectiveAnnualRate());
        assertNull(r.coverageBp());
    }

    @Test
    void anOfferWhoseFeesTakeTheWholeAmountIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> FinancingAnalysis.analyse(
                new FinancingAnalysis.Offer("x", 100_000, Percent.ZERO, 12, 100_000, 0), null));
    }

    private static FleetExpansion.Vehicle taxi() {
        // 10 000 000, 4 000 000 down, 6 000 000 at 0 % over 6 months, 100 000 fees;
        // 30 000 × 25 days, 30 % commission, 150 000 running costs a month
        return new FleetExpansion.Vehicle("Taxi", 1, 10_000_000, 4_000_000, Percent.ZERO, 6, 100_000, 0, 30_000, 25,
                3_000, 0, 150_000);
    }

    @Test
    void anExtraVehiclePaysBackTheMoneyPutInAfterItsLoan() {
        FleetExpansion.Result r = FleetExpansion.simulate(List.of(taxi()), Scenario.BASE.defaults(), 36,
                YearMonth.of(2027, 1), null, null);
        assertEquals(4_100_000, r.investment());
        // 750 000 − 225 000 − 150 000 − 1 000 000
        assertEquals(-625_000, r.monthlyNet());
        assertEquals(-4_725_000, r.rows().get(0).net());
        assertEquals(-7_850_000, r.rows().get(5).cumulative());
        assertEquals(375_000, r.rows().get(6).net());
        // 7 850 000 ÷ 375 000 = 20.9 → 21 months after the loan: month 27 (cumulative 25 000)
        assertEquals(27, r.paybackMonth());
        assertEquals(25_000, r.rows().get(26).cumulative());
        assertEquals("2029-03", r.rows().get(26).month());
        assertNull(r.minimum());
    }

    @Test
    void withTheExistingFleetTheSimulationShowsTheLowestCash() {
        FleetExpansion.Result r = FleetExpansion.simulate(List.of(taxi()), Scenario.BASE.defaults(), 36,
                YearMonth.of(2027, 1), 5_000_000L, Collections.nCopies(36, 100_000L));
        assertEquals(375_000L, r.rows().get(0).closing());
        assertEquals(-150_000L, r.rows().get(1).closing());
        assertEquals("2027-02", r.firstNegative());
        // month 6: 375 000 − 5 × 525 000
        assertEquals(-2_250_000L, r.minimum());
    }

    @Test
    void pastTheFleetProjectionNoClosingCashIsGuessed() {
        FleetExpansion.Result r = FleetExpansion.simulate(List.of(taxi()), Scenario.BASE.defaults(), 12,
                YearMonth.of(2027, 1), 5_000_000L, List.of(100_000L, 100_000L));
        assertEquals(-150_000L, r.rows().get(1).closing());
        assertNull(r.rows().get(2).closing());
        assertNull(r.rows().get(2).fleetNet());
        assertEquals(-150_000L, r.minimum());
    }

    @Test
    void theOptimisticScenarioScalesTheNewVehiclesToo() {
        // collections 825 000 (110 %), commission 247 500, costs 142 500 (95 %)
        FleetExpansion.Result r = FleetExpansion.simulate(List.of(taxi()), Scenario.OPTIMISTIC.defaults(), 12,
                YearMonth.of(2027, 1), null, null);
        assertEquals(825_000, r.rows().get(6).collections());
        assertEquals(247_500, r.rows().get(6).driver());
        assertEquals(142_500, r.rows().get(6).costs());
        assertEquals(435_000, r.rows().get(6).net());
    }
}
