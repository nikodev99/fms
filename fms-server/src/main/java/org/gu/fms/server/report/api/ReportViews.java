package org.gu.fms.server.report.api;

import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.domain.report.CashForecast;
import org.gu.fms.domain.report.DriverComparison;
import org.gu.fms.domain.report.VehicleProfitability;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/** Standard reports (ADR SaaS-009). Amounts in minor units of {@code currency}; ratios in basis points. */
public final class ReportViews {

    private ReportViews() {
    }

    /** True profit of each vehicle over the months [from, to], best first. */
    public record VehiclesReport(String from, String to, List<VehicleProfitability.Row> vehicles, long revenue,
                                 long profit, String currency) {
    }

    /** Drivers over [from, to]; {@code projected}: the period goes beyond today, the projection is meaningful. */
    public record DriversReport(LocalDate from, LocalDate to, LocalDate today, boolean projected,
                                List<DriverComparison.Row> drivers, long expected, long received,
                                long projectedExpected, long projectedReceived, String currency) {
    }

    /**
     * Figures of a month (or a sum of months): revenue and charges of the operating result, result, collections
     * received, cash in and out (every movement but internal transfers).
     */
    public record MonthFigures(String month, long revenue, long charges, long result, long collections, long cashIn,
                               long cashOut) {
    }

    /** Changes in basis points against the previous figure; null when the previous figure is zero. */
    public record Changes(Long revenue, Long charges, Long result, Long collections) {

        public static Changes of(MonthFigures current, MonthFigures previous) {
            return new Changes(change(current.revenue(), previous.revenue()),
                    change(current.charges(), previous.charges()), change(current.result(), previous.result()),
                    change(current.collections(), previous.collections()));
        }

        public static Long change(long current, long previous) {
            if (previous == 0) {
                return null;
            }
            return BigDecimal.valueOf(current - previous).multiply(BigDecimal.valueOf(10_000))
                    .divide(BigDecimal.valueOf(Math.abs(previous)), 0, RoundingMode.HALF_UP).longValueExact();
        }
    }

    public record CategoryCompare(long categoryId, String name, TransactionDirection direction, long current,
                                  long previous, Long changeBp) {
    }

    /**
     * {@code month} against {@code previousMonth} (same month last year), year to date against the previous year's
     * same months; {@code series}: every month from January of last year to {@code month}.
     */
    public record ComparisonReport(String month, String previousMonth, MonthFigures current, MonthFigures previous,
                                   Changes changes, MonthFigures yearToDate, MonthFigures previousYearToDate,
                                   Changes yearToDateChanges, List<MonthFigures> series,
                                   List<CategoryCompare> categories, String currency) {
    }

    /**
     * @param recoveryBp      share of the expected actually received over the last 90 validated days
     * @param usualExpenses   operating outflows of a usual month (average of the last 3 full months)
     * @param reserved        Σ of the funds when the GL is on (money already set aside), null otherwise
     */
    public record ForecastReport(LocalDate today, long recoveryBp, long usualExpenses, CashForecast.Result forecast,
                                 Long reserved, String currency) {
    }

    /**
     * @param coverBp share of the next instalment that the loan's fund already holds (null without fund or due)
     */
    public record LoanStatement(long loanId, String label, long principal, long paidPrincipal, long paidInterest,
                                long paidInsurance, long outstanding, long remainingInterest, long remainingInsurance,
                                int dueCount, LocalDate lastDueDate, LocalDate nextDueDate, Long nextDueAmount,
                                Long fundBalance, Long coverBp, String currency) {
    }
}
