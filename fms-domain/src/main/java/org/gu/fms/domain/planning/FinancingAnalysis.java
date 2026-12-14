package org.gu.fms.domain.planning;

import org.gu.fms.domain.common.Percent;
import org.gu.fms.domain.loan.LoanFrequency;
import org.gu.fms.domain.loan.LoanSchedule;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Compares financing offers for the same purchase (Premium, ADR SaaS-013): monthly payment, total cost of the
 * credit, effective annual rate and whether the vehicle's expected contribution covers the payment.
 *
 * <p>The fees are withheld at disbursement (ADR SaaS-011): the borrower receives amount − fees and repays the
 * whole amount with interest and insurance. The effective rate is the monthly rate that equates what is received
 * with the payments, compounded over 12 months — it includes fees and insurance, so offers compare on one figure.
 */
public final class FinancingAnalysis {

    private FinancingAnalysis() {
    }

    /**
     * @param amount            amount borrowed
     * @param annualRate        nominal annual interest rate
     * @param months            number of monthly instalments
     * @param fees              fees withheld at disbursement
     * @param monthlyInsurance  insurance added to each instalment
     */
    public record Offer(String label, long amount, Percent annualRate, int months, long fees, long monthlyInsurance) {
    }

    /**
     * @param monthlyPayment       instalment, insurance included (the first one; the last may differ by rounding)
     * @param received             amount − fees
     * @param totalPaid            sum of the instalments
     * @param costOfCredit         interest + insurance + fees
     * @param effectiveAnnualRate  effective annual rate, percent, 2 decimals
     * @param coverageBp           expected monthly contribution ÷ payment, basis points; null without contribution
     * @param monthlyMargin        expected monthly contribution − payment; null without contribution
     */
    public record Result(String label, long amount, BigDecimal annualRate, int months, long fees, long monthlyPayment,
                         long received, long totalInterest, long totalInsurance, long totalPaid, long costOfCredit,
                         BigDecimal effectiveAnnualRate, Long coverageBp, Long monthlyMargin) {
    }

    /** @param contribution expected monthly contribution of the vehicle before financing; null if not given */
    public static List<Result> compare(List<Offer> offers, Long contribution) {
        List<Result> results = new ArrayList<>();
        for (Offer o : offers) {
            results.add(analyse(o, contribution));
        }
        return List.copyOf(results);
    }

    public static Result analyse(Offer o, Long contribution) {
        if (o.amount() <= 0 || o.months() < 1 || o.fees() < 0 || o.fees() >= o.amount() || o.monthlyInsurance() < 0) {
            throw new IllegalArgumentException("offer");
        }
        LoanSchedule.Result s = LoanSchedule.build(o.amount(), o.annualRate(), o.months(), LoanFrequency.MONTHLY,
                LocalDate.of(2000, 1, 31), o.monthlyInsurance(), null);
        long payment = s.lines().get(0).total();
        long received = o.amount() - o.fees();
        long totalPaid = s.totalPaid();
        long cost = s.totalInterest() + s.totalInsurance() + o.fees();
        BigDecimal monthly = irr(received, s.lines().stream().mapToLong(LoanSchedule.Line::total).toArray());
        BigDecimal annual = BigDecimal.ONE.add(monthly).pow(12, MathContext.DECIMAL128).subtract(BigDecimal.ONE)
                .multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP);
        Long coverage = null;
        Long margin = null;
        if (contribution != null) {
            coverage = BigDecimal.valueOf(contribution).multiply(BigDecimal.valueOf(10_000))
                    .divide(BigDecimal.valueOf(payment), 0, RoundingMode.HALF_UP).longValueExact();
            margin = contribution - payment;
        }
        return new Result(o.label(), o.amount(), o.annualRate().value(), o.months(), o.fees(), payment, received,
                s.totalInterest(), s.totalInsurance(), totalPaid, cost, annual, coverage, margin);
    }

    /** Monthly rate r ≥ 0 with Σ payments[k] / (1 + r)^(k+1) = received, by bisection in decimal arithmetic. */
    static BigDecimal irr(long received, long[] payments) {
        long total = 0;
        for (long p : payments) {
            total += p;
        }
        if (total <= received) {
            return BigDecimal.ZERO;
        }
        BigDecimal target = BigDecimal.valueOf(received);
        BigDecimal lo = BigDecimal.ZERO;
        BigDecimal hi = new BigDecimal("0.05");
        while (presentValue(payments, hi).compareTo(target) > 0) {
            hi = hi.multiply(BigDecimal.valueOf(2));
        }
        for (int i = 0; i < 80; i++) {
            BigDecimal mid = lo.add(hi).divide(BigDecimal.valueOf(2), 30, RoundingMode.HALF_EVEN);
            if (presentValue(payments, mid).compareTo(target) > 0) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return lo.add(hi).divide(BigDecimal.valueOf(2), 20, RoundingMode.HALF_EVEN);
    }

    private static BigDecimal presentValue(long[] payments, BigDecimal rate) {
        MathContext mc = MathContext.DECIMAL64;
        BigDecimal factor = BigDecimal.ONE.add(rate);
        BigDecimal discount = BigDecimal.ONE;
        BigDecimal pv = BigDecimal.ZERO;
        for (long p : payments) {
            discount = discount.divide(factor, mc);
            pv = pv.add(BigDecimal.valueOf(p).multiply(discount, mc), mc);
        }
        return pv;
    }
}
