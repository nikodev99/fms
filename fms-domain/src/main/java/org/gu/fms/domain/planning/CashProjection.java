package org.gu.fms.domain.planning;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Month-by-month cash projection (Premium, ADR SaaS-013): from today's consolidated cash, each month adds its expected
 * collections (scaled by the scenario) and takes its salaries, its usual operating costs (scaled by the scenario) and
 * its loan instalments (as scheduled). Amounts in minor units; no floating point.
 */
public final class CashProjection {

    private CashProjection() {
    }

    /**
     * What a month is expected to bring and cost, before any scenario.
     *
     * @param collections expected collections, already weighted by the observed recovery rate
     * @param salaries    salaries paid in the month (net), contractual
     * @param operating   usual operating outflows
     * @param loans       instalments due in the month (principal, interest, insurance), contractual
     */
    public record Month(String month, long collections, long salaries, long operating, long loans) {
    }

    public record Row(String month, long collections, long salaries, long operating, long loans, long net,
                      long closing) {
    }

    /**
     * @param minimum       lowest closing cash over the horizon
     * @param firstNegative first month whose closing cash is below zero; null if none
     */
    public record Result(Scenario scenario, long opening, List<Row> rows, long minimum, String firstNegative,
                         long closing) {
    }

    public static Result project(long opening, List<Month> months, Scenario.Assumptions a) {
        List<Row> rows = new ArrayList<>();
        long cash = opening;
        long minimum = opening;
        String firstNegative = null;
        for (Month m : months) {
            long collections = scale(m.collections(), a.collectionsBp());
            long operating = scale(m.operating(), a.costsBp());
            long net = collections - m.salaries() - operating - m.loans();
            cash += net;
            rows.add(new Row(m.month(), collections, m.salaries(), operating, m.loans(), net, cash));
            minimum = Math.min(minimum, cash);
            if (cash < 0 && firstNegative == null) {
                firstNegative = m.month();
            }
        }
        return new Result(a.scenario(), opening, List.copyOf(rows), minimum, firstNegative, cash);
    }

    /** {@code amount} × {@code bp} / 10 000, rounded half up. */
    static long scale(long amount, int bp) {
        return BigDecimal.valueOf(amount).multiply(BigDecimal.valueOf(bp))
                .divide(BigDecimal.valueOf(10_000), 0, RoundingMode.HALF_UP).longValueExact();
    }
}
