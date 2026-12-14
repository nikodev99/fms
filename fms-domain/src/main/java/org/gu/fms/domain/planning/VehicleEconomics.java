package org.gu.fms.domain.planning;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Economics of one vehicle (Premium, ADR SaaS-013): break-even per worked day, return on investment and payback of
 * the purchase price. Observed figures only — the recent window (usually the last 3 full months) gives the pace,
 * the figures since the start of operations give what has already been earned.
 *
 * <p>Break-even per worked day = costs that do not follow the collections ÷ (worked days × (1 − commission)). The
 * driver's commission follows the collections, so it is taken off each franc collected; a fixed salary, the
 * operating costs, the repairs and the financial charges (interest, insurance) do not. The cash break-even adds
 * the loan principal: what the vehicle must bring in for the cash not to fall, not only to make a profit.
 */
public final class VehicleEconomics {

    private VehicleEconomics() {
    }

    /**
     * @param months           length of the recent window, in months (≥ 1)
     * @param activeDays       days of the window with collections from this vehicle
     * @param revenue          inflows attributed to the vehicle over the window
     * @param operating        operating outflows (repairs excluded) over the window
     * @param repairs          repairs over the window
     * @param driverCost       driver cost charged to the vehicle over the window (salaries, commissions, charges)
     * @param financialCharges loan interest, insurance and fees over the window
     * @param principal        loan principal repaid over the window
     * @param commissionBp     commission of the vehicle's driver, in basis points of the collections; null: none
     * @param lifetimeProfit   profit since the start of operations
     * @param monthsOwned      months since the start of operations (or the acquisition), ≥ 1
     * @param purchasePrice    purchase price; null if unknown
     * @param repairsLifetime  repairs since the start of operations
     * @param repairThreshold  maximum accumulated repairs set on the vehicle; null if none
     */
    public record Input(long vehicleId, String registration, int months, int activeDays, long revenue, long operating,
                        long repairs, long driverCost, long financialCharges, long principal, Integer commissionBp,
                        long lifetimeProfit, int monthsOwned, Long purchasePrice, long repairsLifetime,
                        Long repairThreshold) {
    }

    public enum Signal {
        /** Accumulated repairs reached the vehicle's threshold: assess replacing or selling it. */
        REPAIR_THRESHOLD,
        /** Lost money over the recent window. */
        LOSS_MAKING,
        /** Brings in less per worked day than its break-even. */
        BELOW_BREAK_EVEN,
        /** Has not repaid its price and, at the current pace, never will. */
        NO_PAYBACK
    }

    /**
     * @param breakEvenDaily     collections per worked day to make no loss; null without worked days
     * @param cashBreakEvenDaily the same, loan principal included; null without worked days
     * @param averageDaily       collections per worked day over the window; null without worked days
     * @param monthlyProfit      average profit per month over the window
     * @param monthlyContribution average per month of what the vehicle brings before financing (interest, insurance
     *                           and principal): what can serve a loan
     * @param roiBp              lifetime profit ÷ purchase price, basis points; null without price
     * @param annualRoiBp        the same per year of operation; null without price
     * @param recovered          the lifetime profit covers the purchase price
     * @param monthsToPayback    months still needed at the current pace (0 if recovered); null if never or no price
     */
    public record Row(long vehicleId, String registration, int activeDays, BigDecimal daysPerMonth, long revenue,
                      long fixedCosts, long variableDriverCost, Long breakEvenDaily, Long cashBreakEvenDaily,
                      Long averageDaily, long monthlyProfit, long monthlyContribution, long lifetimeProfit, Long purchasePrice, Long roiBp,
                      Long annualRoiBp, boolean recovered, Long monthsToPayback, long repairsLifetime,
                      Long repairThreshold, List<Signal> signals) {
    }

    private static final BigDecimal TEN_THOUSAND = BigDecimal.valueOf(10_000);

    public static Row of(Input in) {
        if (in.months() < 1 || in.monthsOwned() < 1) {
            throw new IllegalArgumentException("months");
        }
        int bp = in.commissionBp() == null ? 0 : Math.max(0, Math.min(10_000, in.commissionBp()));
        long variable = Math.min(in.driverCost(), divide(BigDecimal.valueOf(in.revenue()).multiply(BigDecimal.valueOf(bp)),
                TEN_THOUSAND));
        long fixedDriver = in.driverCost() - variable;
        long fixed = in.operating() + in.repairs() + fixedDriver + in.financialCharges();
        Long breakEven = null;
        Long cashBreakEven = null;
        Long average = null;
        if (in.activeDays() > 0 && bp < 10_000) {
            // fixed ÷ (days × (1 − bp / 10 000)) = fixed × 10 000 ÷ (days × (10 000 − bp)); rounded up: a minimum
            BigDecimal denominator = BigDecimal.valueOf((long) in.activeDays() * (10_000 - bp));
            breakEven = up(BigDecimal.valueOf(fixed).multiply(TEN_THOUSAND), denominator);
            cashBreakEven = up(BigDecimal.valueOf(fixed + in.principal()).multiply(TEN_THOUSAND), denominator);
        }
        if (in.activeDays() > 0) {
            average = divide(BigDecimal.valueOf(in.revenue()), BigDecimal.valueOf(in.activeDays()));
        }
        long profit = in.revenue() - in.operating() - in.repairs() - in.driverCost() - in.financialCharges();
        long monthlyProfit = divide(BigDecimal.valueOf(profit), BigDecimal.valueOf(in.months()));
        long contribution = divide(BigDecimal.valueOf(profit + in.financialCharges()), BigDecimal.valueOf(in.months()));

        Long roi = null;
        Long annual = null;
        boolean recovered = false;
        Long payback = null;
        Long price = in.purchasePrice();
        if (price != null && price > 0) {
            roi = divide(BigDecimal.valueOf(in.lifetimeProfit()).multiply(TEN_THOUSAND), BigDecimal.valueOf(price));
            annual = divide(BigDecimal.valueOf(roi).multiply(BigDecimal.valueOf(12)), BigDecimal.valueOf(in.monthsOwned()));
            recovered = in.lifetimeProfit() >= price;
            if (recovered) {
                payback = 0L;
            } else if (monthlyProfit > 0) {
                payback = up(BigDecimal.valueOf(price - in.lifetimeProfit()), BigDecimal.valueOf(monthlyProfit));
            }
        }

        List<Signal> signals = new ArrayList<>();
        if (in.repairThreshold() != null && in.repairsLifetime() >= in.repairThreshold()) {
            signals.add(Signal.REPAIR_THRESHOLD);
        }
        if (profit < 0) {
            signals.add(Signal.LOSS_MAKING);
        }
        if (average != null && breakEven != null && average < breakEven) {
            signals.add(Signal.BELOW_BREAK_EVEN);
        }
        if (price != null && price > 0 && !recovered && payback == null) {
            signals.add(Signal.NO_PAYBACK);
        }
        BigDecimal daysPerMonth = BigDecimal.valueOf(in.activeDays())
                .divide(BigDecimal.valueOf(in.months()), 1, RoundingMode.HALF_UP);
        return new Row(in.vehicleId(), in.registration(), in.activeDays(), daysPerMonth, in.revenue(), fixed, variable,
                breakEven, cashBreakEven, average, monthlyProfit, contribution, in.lifetimeProfit(), price, roi, annual, recovered,
                payback, in.repairsLifetime(), in.repairThreshold(), List.copyOf(signals));
    }

    static long divide(BigDecimal a, BigDecimal b) {
        return a.divide(b, 0, RoundingMode.HALF_UP).longValueExact();
    }

    static long up(BigDecimal a, BigDecimal b) {
        return a.divide(b, 0, RoundingMode.CEILING).longValueExact();
    }
}
