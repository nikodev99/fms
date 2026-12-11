package org.gu.fms.domain.fund;

import org.gu.fms.domain.allocation.AllocationBasis;
import org.gu.fms.domain.allocation.AllocationRule;
import org.gu.fms.domain.common.Percent;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Répartition des versements d'un jour validé dans les GL (ADR SaaS-009, décision du 10/12/2026 : à la validation du
 * point journalier). Ce qui n'est pas réparti reste au propriétaire.
 * <ul>
 *   <li>Salaires : la commission de chaque chauffeur sur ses versements validés, plus la part du jour des fixes
 *       mensuels (chauffeurs et employés actifs).</li>
 *   <li>Emprunts : la part du jour de l'échéance du mois de chaque emprunt actif.</li>
 *   <li>Provisions : % des versements ; % des versements après la part des salaires ; montant fixe mensuel ; montant
 *       fixe mensuel × véhicules en activité. Le montant par km se répartit quand un kilométrage plus élevé est relevé
 *       ({@link #perKm}).</li>
 * </ul>
 * Un montant mensuel se répartit par jour calendaire : la part du jour J est arrondi(M × J / jours du mois) −
 * arrondi(M × (J − 1) / jours du mois), de sorte qu'un mois entièrement validé donne exactement M. Les parts fixes ne
 * sont comptées qu'une fois par jour, à la première validation du jour ({@code firstOfDay}).
 */
public final class FundAllocator {

    private static final RoundingMode ROUNDING = RoundingMode.HALF_UP;

    private FundAllocator() {
    }

    /** Versements validés d'un chauffeur dans ce lot ; {@code commissionRate} null sans commission. */
    public record DriverCollection(long driverId, Money received, Percent commissionRate) {
    }

    /** GL d'un emprunt et son échéance du mois (capital + intérêts + assurance). */
    public record LoanTarget(long fundId, Money monthInstalment) {
    }

    /** GL d'une règle de provision activent. */
    public record ProvisionTarget(long fundId, AllocationRule rule) {
    }

    /**
     * @param firstOfDay       première validation de ce jour : les parts fixes s'ajoutent
     * @param monthlySalaries  somme des fixes mensuels des chauffeurs et employés actifs
     * @param vehiclesInService véhicules en activité ce jour (pour le fixe par véhicule)
     */
    public record Input(LocalDate day, boolean firstOfDay, List<DriverCollection> collections, long payrollFundId,
                        Money monthlySalaries, List<LoanTarget> loans, List<ProvisionTarget> provisions,
                        int vehiclesInService, CurrencyUnit currency) {
    }

    /** Montant affecté à un GL ; {@code basis} : clé de texte de la base de calcul. */
    public record Share(long fundId, Money amount, String basis) {
    }

    public record Result(Money collections, List<Share> shares, Money allocated, Money leftToOwner) {
    }

    public static Result allocate(Input in) {
        Money zero = Money.zero(in.currency());
        Money collected = zero;
        Money commission = zero;
        for (DriverCollection c : in.collections()) {
            collected = collected.plus(c.received());
            if (c.commissionRate() != null && c.received().isPositive()) {
                commission = commission.plus(c.received().percent(c.commissionRate().value(), ROUNDING));
            }
        }
        List<Share> shares = new ArrayList<>();
        Money payroll = commission;
        if (in.firstOfDay() && in.monthlySalaries() != null) {
            payroll = payroll.plus(dailyShare(in.monthlySalaries(), in.day()));
        }
        add(shares, in.payrollFundId(), payroll, "fund.basis.payroll");
        if (in.firstOfDay()) {
            for (LoanTarget l : in.loans()) {
                add(shares, l.fundId(), dailyShare(l.monthInstalment(), in.day()), "fund.basis.loan");
            }
        }
        Money positive = collected.isNegative() ? zero : collected;
        Money net = positive.minus(payroll);
        if (net.isNegative()) {
            net = zero;
        }
        for (ProvisionTarget p : in.provisions()) {
            AllocationRule r = p.rule();
            if (!r.active() || r.basis() == null) {
                continue;
            }
            Money amount = switch (r.basis()) {
                case COLLECTIONS_PERCENT -> r.rate() == null ? zero : positive.percent(r.rate().value(), ROUNDING);
                case NET_COLLECTIONS_PERCENT -> r.rate() == null ? zero : net.percent(r.rate().value(), ROUNDING);
                case FIXED_MONTHLY -> in.firstOfDay() && r.amount() != null ? dailyShare(r.amount(), in.day()) : zero;
                case FIXED_MONTHLY_PER_VEHICLE -> in.firstOfDay() && r.amount() != null
                        ? dailyShare(r.amount().times(Math.max(0, in.vehiclesInService())), in.day()) : zero;
                case PER_KM -> zero;
            };
            add(shares, p.fundId(), amount, "fund.basis." + r.basis().name());
        }
        Money allocated = zero;
        for (Share s : shares) {
            allocated = allocated.plus(s.amount());
        }
        return new Result(collected, List.copyOf(shares), allocated, collected.minus(allocated));
    }

    /** Part du jour d'un montant mensuel (arrondi cumulatif : un mois complet donne exactement le montant). */
    public static Money dailyShare(Money monthly, LocalDate day) {
        int days = day.lengthOfMonth();
        int index = day.getDayOfMonth();
        return Money.of(cumulative(monthly.minor(), index, days) - cumulative(monthly.minor(), index - 1, days),
                monthly.currency());
    }

    /** Provision au kilomètre pour {@code km} kilomètres parcourus (0 si la règle n'est pas au km). */
    public static Money perKm(AllocationRule rule, long km, CurrencyUnit currency) {
        if (rule == null || !rule.active() || rule.basis() != AllocationBasis.PER_KM || rule.amount() == null || km <= 0) {
            return Money.zero(currency);
        }
        return rule.amount().times(km);
    }

    private static long cumulative(long monthly, int index, int days) {
        return BigDecimal.valueOf(monthly).multiply(BigDecimal.valueOf(index))
                .divide(BigDecimal.valueOf(days), 0, ROUNDING).longValueExact();
    }

    private static void add(List<Share> shares, long fundId, Money amount, String basis) {
        if (amount != null && !amount.isZero()) {
            shares.add(new Share(fundId, amount, basis));
        }
    }
}
