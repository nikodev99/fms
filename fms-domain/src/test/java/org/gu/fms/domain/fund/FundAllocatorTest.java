package org.gu.fms.domain.fund;

import org.gu.fms.domain.allocation.AllocationBasis;
import org.gu.fms.domain.allocation.AllocationPurpose;
import org.gu.fms.domain.allocation.AllocationRule;
import org.gu.fms.domain.common.Percent;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FundAllocatorTest {

    private static final CurrencyUnit XAF = CurrencyUnit.XAF;
    private static final LocalDate DEC_10 = LocalDate.of(2026, 12, 10);

    private static Money xaf(long v) {
        return Money.of(v, XAF);
    }

    private static AllocationRule rule(AllocationBasis basis, String rate, Long amount) {
        return new AllocationRule(1L, 0, "r", AllocationPurpose.MAINTENANCE, basis, rate == null ? null : Percent.of(rate),
                amount == null ? null : xaf(amount), true, "m");
    }

    private static Map<Long, Long> byFund(FundAllocator.Result r) {
        return r.shares().stream().collect(Collectors.toMap(FundAllocator.Share::fundId, s -> s.amount().minor()));
    }

    private static FundAllocator.Input input(boolean first) {
        return new FundAllocator.Input(DEC_10, first,
                List.of(new FundAllocator.DriverCollection(1, xaf(20_000), Percent.of("25")),
                        new FundAllocator.DriverCollection(2, xaf(15_000), null)),
                100, xaf(310_000),
                List.of(new FundAllocator.LoanTarget(200, xaf(265_714))),
                List.of(new FundAllocator.ProvisionTarget(301, rule(AllocationBasis.COLLECTIONS_PERCENT, "15", null)),
                        new FundAllocator.ProvisionTarget(302, rule(AllocationBasis.NET_COLLECTIONS_PERCENT, "10", null)),
                        new FundAllocator.ProvisionTarget(303, rule(AllocationBasis.FIXED_MONTHLY, null, 62_000L)),
                        new FundAllocator.ProvisionTarget(304, rule(AllocationBasis.FIXED_MONTHLY_PER_VEHICLE, null, 31_000L)),
                        new FundAllocator.ProvisionTarget(305, rule(AllocationBasis.PER_KM, null, 15L))),
                4, XAF);
    }

    @Test
    void theFirstValidationOfADayAddsTheFixedShares() {
        FundAllocator.Result r = FundAllocator.allocate(input(true));
        Map<Long, Long> s = byFund(r);
        // payroll: 25 % × 20 000 = 5 000 of commission + 310 000 × 10/31 − 310 000 × 9/31 = 10 000 of fixed salaries
        assertEquals(15_000, s.get(100L));
        // loan: 265 714 × 10/31 − 265 714 × 9/31 = 85 714 − 77 143
        assertEquals(8_571, s.get(200L));
        assertEquals(5_250, s.get(301L), "15 % of 35 000");
        assertEquals(2_000, s.get(302L), "10 % of (35 000 − 15 000 of payroll)");
        assertEquals(2_000, s.get(303L), "62 000 ÷ 31");
        assertEquals(4_000, s.get(304L), "31 000 × 4 vehicles ÷ 31");
        assertEquals(null, s.get(305L), "the km rule waits for a mileage reading");
        assertEquals(xaf(35_000), r.collections());
        assertEquals(xaf(36_821), r.allocated());
        assertEquals(xaf(-1_821), r.leftToOwner(), "the owner's fund carries the fixed shares of a weak day");
    }

    @Test
    void aLaterValidationOfTheSameDayAllocatesOnlyItsCollections() {
        Map<Long, Long> s = byFund(FundAllocator.allocate(input(false)));
        assertEquals(5_000, s.get(100L));
        assertEquals(null, s.get(200L));
        assertEquals(5_250, s.get(301L));
        assertEquals(3_000, s.get(302L), "10 % of (35 000 − 5 000)");
        assertEquals(null, s.get(303L));
    }

    @Test
    void aWholeMonthOfDailySharesGivesExactlyTheMonthlyAmount() {
        long total = 0;
        for (int d = 1; d <= 31; d++) {
            total += FundAllocator.dailyShare(xaf(265_714), LocalDate.of(2026, 12, d)).minor();
        }
        assertEquals(265_714, total);
        long feb = 0;
        for (int d = 1; d <= 28; d++) {
            feb += FundAllocator.dailyShare(xaf(100_001), LocalDate.of(2027, 2, d)).minor();
        }
        assertEquals(100_001, feb);
    }

    @Test
    void perKmOnlyForAnActiveKmRule() {
        assertEquals(xaf(4_500), FundAllocator.perKm(rule(AllocationBasis.PER_KM, null, 15L), 300, XAF));
        assertEquals(xaf(0), FundAllocator.perKm(rule(AllocationBasis.FIXED_MONTHLY, null, 15L), 300, XAF));
        assertEquals(xaf(0), FundAllocator.perKm(rule(AllocationBasis.PER_KM, null, 15L), -20, XAF));
    }

    @Test
    void creditNotesBeyondTheDayCollectionsAllocateNoPercentage() {
        FundAllocator.Input in = new FundAllocator.Input(DEC_10, false,
                List.of(new FundAllocator.DriverCollection(1, xaf(-5_000), Percent.of("25"))), 100, xaf(0), List.of(),
                List.of(new FundAllocator.ProvisionTarget(301, rule(AllocationBasis.COLLECTIONS_PERCENT, "15", null))),
                0, XAF);
        FundAllocator.Result r = FundAllocator.allocate(in);
        assertEquals(List.of(), r.shares());
        assertEquals(xaf(-5_000), r.leftToOwner());
    }
}
