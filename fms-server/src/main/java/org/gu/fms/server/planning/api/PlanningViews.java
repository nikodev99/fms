package org.gu.fms.server.planning.api;

import org.gu.fms.domain.planning.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Premium planning (ADR SaaS-013). Amounts in minor units of {@code currency}. */
public final class PlanningViews {

    private PlanningViews() {
    }

    public record AssumptionView(Scenario scenario, int collectionsBp, int costsBp) {
    }

    /** What a month is expected to bring and cost before any scenario (collections already weighted). */
    public record MonthInputView(String month, long planned, long collections, long salaries, long operating,
                                 long loans) {
    }

    /**
     * @param rateBp          recovery rate of the last 90 validated days applied to the planned collections
     * @param monthlyExpenses usual operating outflows of a full month (average of the last 3 full months)
     * @param reserved        balance of the envelopes (money already set aside); null without envelopes
     */
    public record ForecastView(LocalDate today, int horizon, long opening, long rateBp, long monthlyExpenses,
                               List<MonthInputView> inputs, List<AssumptionView> assumptions,
                               List<CashProjection.Result> scenarios, Long reserved, String currency) {
    }

    /**
     * @param from    first month of the recent window (yyyy-MM)
     * @param to      last month of the recent window
     * @param partial no full month since the start of operations: the window is the current month to date
     * @param since   start of the lifetime figures (start of operations)
     */
    public record VehiclesView(String from, String to, int months, boolean partial, String since,
                               List<VehicleEconomics.Row> rows, String currency) {
    }

    /** Percentages with at most 2 decimals; amounts in minor units. */
    public record ExpansionVehicle(String label, Integer count, Long price, Long downPayment, BigDecimal annualRate,
                                   Integer loanMonths, Long fees, Long monthlyInsurance, Long dailyCollection,
                                   Integer daysPerMonth, BigDecimal commission, Long fixedSalary, Long monthlyCosts) {
    }

    /** @param horizon months simulated, the purchase month included (12 to 60) */
    public record ExpansionRequest(List<ExpansionVehicle> vehicles, Integer horizon) {
    }

    /**
     * @param first        purchase month (next month)
     * @param fleetMonths  months over which the existing fleet's cash is projected (closing cash shown)
     */
    public record ExpansionView(String first, int horizon, int fleetMonths, List<FleetExpansion.Result> scenarios,
                                String currency) {
    }

    public record FinancingOffer(String label, Long amount, BigDecimal annualRate, Integer months, Long fees,
                                 Long monthlyInsurance) {
    }

    /** @param contribution expected monthly contribution of the vehicle before financing; optional */
    public record FinancingRequest(List<FinancingOffer> offers, Long contribution) {
    }

    /** @param cheapest label of the offer with the lowest cost of credit */
    public record FinancingView(List<FinancingAnalysis.Result> offers, Long contribution, String cheapest,
                                String lowestRate, String currency) {
    }
}
