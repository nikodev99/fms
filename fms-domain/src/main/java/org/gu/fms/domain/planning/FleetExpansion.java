package org.gu.fms.domain.planning;

import org.gu.fms.domain.common.Percent;
import org.gu.fms.domain.loan.LoanFrequency;
import org.gu.fms.domain.loan.LoanSchedule;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * Simulation of new vehicles added to the fleet (Premium, ADR SaaS-013). The purchase takes the down payment and
 * the fees withheld from the loan (ADR SaaS-011). Each month every vehicle brings its collections
 * (scaled by the scenario), pays its driver (commission on what is collected, plus any fixed salary), its running
 * costs (scaled by the scenario) and its instalment while the loan runs. Added to the existing fleet's own monthly
 * net (the cash projection of the same scenario), it shows the lowest cash and when the money put in comes back.
 * The purchase is at the start of the first month; that month already runs (and pays the first instalment).
 */
public final class FleetExpansion {

    private FleetExpansion() {
    }

    /**
     * @param count             number of identical vehicles
     * @param price             purchase price of one vehicle
     * @param downPayment       paid from the treasury (price − down payment is borrowed)
     * @param annualRate        loan rate; ignored without loan
     * @param loanMonths        loan duration; ignored without loan
     * @param fees              loan fees, withheld at disbursement
     * @param monthlyInsurance  insurance added to each instalment
     * @param dailyCollection   expected collection per worked day
     * @param daysPerMonth      expected worked days per month (downtime, repairs and rest days taken off)
     * @param commissionBp      driver commission, basis points of the collections
     * @param fixedSalary       driver fixed monthly cost (salary and charges)
     * @param monthlyCosts      running costs per month (maintenance, insurance, documents, fuel if paid by the owner)
     */
    public record Vehicle(String label, int count, long price, long downPayment, Percent annualRate, int loanMonths,
                          long fees, long monthlyInsurance, long dailyCollection, int daysPerMonth, int commissionBp,
                          long fixedSalary, long monthlyCosts) {

        long loan() {
            return price - downPayment;
        }
    }

    public record Row(int index, String month, long collections, long driver, long costs, long instalments,
                      long purchase, long net, long cumulative, Long fleetNet, Long closing) {
    }

    /**
     * @param investment       cash put in at month 0 (down payments and fees)
     * @param monthlyNet       net cash of the new vehicles' operations in month 1 (loans running, purchase excluded)
     * @param paybackMonth     first month (1 = purchase month) whose cumulative net is ≥ 0; null beyond the horizon
     * @param minimum          lowest closing cash with the existing fleet, over its projection; null without one
     * @param firstNegative    first month whose closing cash is below zero; null if none or no projection
     */
    public record Result(Scenario scenario, List<Row> rows, long investment, long monthlyNet, Integer paybackMonth,
                         Long minimum, String firstNegative) {
    }

    /**
     * @param vehicles  new vehicles, bought at the start of {@code first}
     * @param a         scenario
     * @param horizon   months simulated, the purchase month included
     * @param first     purchase month
     * @param opening   cash at the start of {@code first} (the existing fleet's projection); null: new vehicles alone
     * @param fleetNets the existing fleet's net cash of each month from {@code first} (same scenario); may be shorter
     *                  than the horizon: past its end the closing cash is not shown (null)
     */
    public static Result simulate(List<Vehicle> vehicles, Scenario.Assumptions a, int horizon, YearMonth first,
                                  Long opening, List<Long> fleetNets) {
        if (horizon < 1 || vehicles.isEmpty()) {
            throw new IllegalArgumentException("horizon");
        }
        long investment = 0;
        List<long[]> schedules = new ArrayList<>();
        for (Vehicle v : vehicles) {
            check(v);
            investment += (long) v.count() * (v.downPayment() + (v.loan() > 0 ? v.fees() : 0));
            long[] instalments = new long[horizon + 1];
            if (v.loan() > 0) {
                // first instalment at the end of the purchase month, as LoanSchedule's first due date
                LoanSchedule.Result s = LoanSchedule.build(v.loan(), v.annualRate(), v.loanMonths(),
                        LoanFrequency.MONTHLY, first.atEndOfMonth(), v.monthlyInsurance(), null);
                for (LoanSchedule.Line l : s.lines()) {
                    if (l.seq() <= horizon) {
                        instalments[l.seq()] = l.total() * v.count();
                    }
                }
            }
            schedules.add(instalments);
        }
        List<Row> rows = new ArrayList<>();
        long cumulative = 0;
        Long cash = opening;
        Long minimum = opening;
        String firstNegative = null;
        Integer payback = null;
        long firstNet = 0;
        for (int m = 1; m <= horizon; m++) {
            long collections = 0;
            long driver = 0;
            long costs = 0;
            long instalments = 0;
            for (int i = 0; i < vehicles.size(); i++) {
                Vehicle v = vehicles.get(i);
                long c = CashProjection.scale(v.dailyCollection() * v.daysPerMonth(), a.collectionsBp())
                        * v.count();
                collections += c;
                driver += BigDecimal.valueOf(c).multiply(BigDecimal.valueOf(v.commissionBp()))
                        .divide(BigDecimal.valueOf(10_000), 0, RoundingMode.HALF_UP).longValueExact()
                        + v.fixedSalary() * v.count();
                costs += CashProjection.scale(v.monthlyCosts(), a.costsBp()) * v.count();
                instalments += schedules.get(i)[m];
            }
            long purchase = m == 1 ? investment : 0;
            long operations = collections - driver - costs - instalments;
            long net = operations - purchase;
            if (m == 1) {
                firstNet = operations;
            }
            cumulative += net;
            if (payback == null && cumulative >= 0) {
                payback = m;
            }
            Long fleetNet = fleetNets != null && m <= fleetNets.size() ? fleetNets.get(m - 1) : null;
            String month = first.plusMonths(m - 1L).toString();
            Long closing = null;
            if (cash != null && fleetNet != null) {
                // the fleet's cash is only known over its projection: no closing guessed beyond it
                cash += net + fleetNet;
                closing = cash;
                minimum = Math.min(minimum, cash);
                if (cash < 0 && firstNegative == null) {
                    firstNegative = month;
                }
            }
            rows.add(new Row(m, month, collections, driver, costs, instalments, purchase, net, cumulative, fleetNet,
                    closing));
        }
        return new Result(a.scenario(), List.copyOf(rows), investment, firstNet, payback, minimum, firstNegative);
    }

    private static void check(Vehicle v) {
        if (v.count() < 1 || v.price() <= 0 || v.downPayment() < 0 || v.downPayment() > v.price()
                || v.dailyCollection() < 0 || v.daysPerMonth() < 0 || v.daysPerMonth() > 31
                || v.commissionBp() < 0 || v.commissionBp() > 10_000 || v.fixedSalary() < 0 || v.monthlyCosts() < 0
                || v.fees() < 0 || v.monthlyInsurance() < 0
                || (v.price() > v.downPayment() && (v.loanMonths() < 1 || v.annualRate() == null || v.fees() >= v.loan()))) {
            throw new IllegalArgumentException("vehicle");
        }
    }
}
