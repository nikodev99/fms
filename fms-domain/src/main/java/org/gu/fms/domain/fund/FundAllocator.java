package org.gu.fms.domain.fund;

import org.gu.fms.domain.allocation.AllocationBasis;
import org.gu.fms.domain.allocation.AllocationRule;
import org.gu.fms.domain.common.Percent;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;
import java.util.*;

/**
 * Répartition des versements dans les enveloppes (ADR SaaS-009, revue par ADR SaaS-010 et SaaS-012 du 12/12/2026).
 *
 * <p>Deux notions séparées :
 * <ul>
 *   <li>le <b>dû</b> d'une enveloppe : ce qu'elle doit recevoir (parts du jour des fixes, commissions, charges,
 *       taxes, échéances, provisions) ;</li>
 *   <li>le <b>versé</b> : ce qu'elle reçoit vraiment des versements validés. On ne répartit jamais plus que le reçu ;
 *       ce qui manque reste dû (« reste à constituer ») et passe en priorité sur les versements suivants.</li>
 * </ul>
 *
 * <p>Ordre, pour un lot de versements validés ({@link #allocate}) :
 * <ol>
 *   <li>Chaque versement d'un chauffeur à la commission paie d'abord, sur son seul montant : sa commission
 *       (Salaires), puis les charges patronales de cette commission (Taxes).</li>
 *   <li>Le reste de chaque versement va au pot de son véhicule ; un emprunt lié à des véhicules ne prend sa part que
 *       dans les pots de ses véhicules.</li>
 *   <li>Le reste de tous les pots est commun : il paie ce qui reste dû, dans l'ordre Salaires → Taxes → emprunts sans
 *       véhicule → provisions ; le reste est au propriétaire.</li>
 * </ol>
 * Tous les emprunts sont dans un seul GL (Emprunts) ; chaque emprunt y garde son dû et son reçu, pour que la règle du
 * véhicule s'applique emprunt par emprunt (ADR SaaS-012). Les parts fixes (salaires fixes, leurs charges, taxes de
 * l'entreprise, échéances, provisions fixes) ne sont que des dûs créés une fois par jour calendaire
 * ({@link #fixedDues}), payés par les versements comme ci-dessus ; un emprunt n'est dû que le mois où tombe une
 * échéance, par part du jour de ce mois (décision du 12/12/2026).
 */
public final class FundAllocator {

    private static final RoundingMode ROUNDING = RoundingMode.HALF_UP;

    public static final String BASIS_COMMISSION = "fund.basis.commission";
    public static final String BASIS_EMPLOYER_COMMISSION = "fund.basis.employerCommission";
    public static final String BASIS_FIXED_SALARY = "fund.basis.fixedSalary";
    public static final String BASIS_EMPLOYER_FIXED = "fund.basis.employerFixed";
    public static final String BASIS_COMPANY_TAX = "fund.basis.companyTax";
    public static final String BASIS_LOAN = "fund.basis.loan";
    public static final String BASIS_DUES = "fund.basis.dues";

    private FundAllocator() {
    }

    // ------------------------------------------------------------------ versements

    /**
     * Versé validé d'un chauffeur sur un véhicule (avoirs déduits ; un total négatif compte pour zéro).
     *
     * @param commissionRate taux de commission du chauffeur, null s'il n'en a pas
     * @param employerRate   somme des taux patronaux qui s'appliquent à lui (zéro s'il n'est pas déclaré)
     */
    public record Collection(long driverId, Long vehicleId, Money received, Percent commissionRate,
                             Percent employerRate) {
    }

    /** Un emprunt actif du GL Emprunts ; {@code vehicleIds} vide : emprunt sans véhicule, payé par le pot commun. */
    public record LoanTarget(long loanId, Set<Long> vehicleIds) {
    }

    /**
     * Enveloppe d'une règle de provision active ; {@code vehicleId} : provision d'un seul véhicule (Premium, ADR
     * SaaS-013), due sur ses seuls versements et payée par eux seuls ; null : toute la flotte.
     */
    public record ProvisionTarget(long fundId, AllocationRule rule, Long vehicleId) {

        public ProvisionTarget(long fundId, AllocationRule rule) {
            this(fundId, rule, null);
        }
    }

    /**
     * Un dû d'une enveloppe ; {@code driverId} / {@code employeeId} : le salarié concerné (Salaires, Taxes) ;
     * {@code loanId} : l'emprunt concerné (GL Emprunts).
     */
    public record Due(long fundId, Money amount, String basis, Long driverId, Long employeeId, Long loanId,
                      String label) {

        public Due(long fundId, Money amount, String basis, Long driverId, Long employeeId, String label) {
            this(fundId, amount, basis, driverId, employeeId, null, label);
        }
    }

    /**
     * Argent des versements affecté à une enveloppe ; {@code basis} : clé de texte de ce qu'il paie ; {@code loanId} :
     * l'emprunt qu'il paie (GL Emprunts).
     */
    public record Funding(long fundId, Money amount, String basis, Long loanId) {
    }

    /** Ce que le versement d'un chauffeur sur un véhicule a payé directement (aperçu de la caisse du jour). */
    public record CollectionSplit(long driverId, Long vehicleId, Money received, Money payroll, Money tax,
                                  Money vehiclePot) {
    }

    /**
     * @param backlog     ce qui reste dû par enveloppe avant ce lot (dûs des jours passés et parts fixes du jour), hors
     *                    GL Emprunts
     * @param loanFundId  le GL Emprunts, null sans lui (alors {@code loans} est vide)
     * @param loans       emprunts actifs ; {@code provisions} : dans l'ordre de priorité entre elles
     * @param loanBacklog ce qui reste dû par emprunt avant ce lot
     */
    public record Input(List<Collection> collections, long payrollFundId, long taxFundId, Long loanFundId,
                        List<LoanTarget> loans, List<ProvisionTarget> provisions, Map<Long, Money> backlog,
                        Map<Long, Money> loanBacklog, CurrencyUnit currency) {
    }

    /**
     * @param dues         dûs créés par ce lot (commissions, charges des commissions, provisions en %)
     * @param fundings     argent affecté, par enveloppe et par base
     * @param toOwner      ce qui reste au propriétaire
     * @param backlogAfter ce qui reste dû après ce lot, par enveloppe (sans les zéros) ; pour le GL Emprunts, la somme
     *                     des emprunts
     * @param loanBacklogAfter ce qui reste dû après ce lot, par emprunt (sans les zéros)
     */
    public record Result(Money collections, List<Due> dues, List<Funding> fundings, Money funded, Money toOwner,
                         Map<Long, Money> backlogAfter, Map<Long, Money> loanBacklogAfter, List<CollectionSplit> splits) {

        /** Somme affectée à une enveloppe dans ce lot. */
        public Money fundedTo(long fundId) {
            Money total = Money.zero(collections.currency());
            for (Funding f : fundings) {
                if (f.fundId() == fundId) {
                    total = total.plus(f.amount());
                }
            }
            return total;
        }

        /** Somme affectée à un emprunt dans ce lot (GL Emprunts). */
        public Money fundedToLoan(long loanId) {
            Money total = Money.zero(collections.currency());
            for (Funding f : fundings) {
                if (f.loanId() != null && f.loanId() == loanId) {
                    total = total.plus(f.amount());
                }
            }
            return total;
        }
    }

    public static Result allocate(Input in) {
        CurrencyUnit cur = in.currency();
        Money zero = Money.zero(cur);
        Map<Long, Money> backlog = positives(in.backlog());
        Map<Long, Money> loanBacklog = positives(in.loanBacklog());
        List<Due> dues = new ArrayList<>();
        Map<String, Money> funded = new LinkedHashMap<>();   // "fundId|basis|loanId" → amount
        List<CollectionSplit> splits = new ArrayList<>();
        Map<Long, Money> pots = new TreeMap<>();             // vehicle → reste
        Map<Long, Money> vehicleCollected = new HashMap<>();
        Map<Long, Money> vehiclePayroll = new HashMap<>();
        Money common = zero;
        Money collected = zero;
        Money payrollShare = zero;

        // 1. chaque versement paie la commission de son chauffeur, puis ses charges patronales
        for (Collection c : in.collections()) {
            Money received = c.received().isNegative() ? zero : c.received();
            collected = collected.plus(received);
            Money rest = received;
            Money toPayroll = zero;
            Money toTax = zero;
            if (c.commissionRate() != null && received.isPositive()) {
                Money commission = received.percent(c.commissionRate().value(), ROUNDING);
                if (commission.isPositive()) {
                    dues.add(new Due(in.payrollFundId(), commission, BASIS_COMMISSION, c.driverId(), null, null));
                    toPayroll = min(commission, rest);
                    rest = rest.minus(toPayroll);
                    add(funded, in.payrollFundId(), toPayroll, BASIS_COMMISSION);
                    backlog.merge(in.payrollFundId(), commission.minus(toPayroll), Money::plus);
                    payrollShare = payrollShare.plus(commission);
                }
                Money employer = c.employerRate() == null ? zero : commission.percent(c.employerRate().value(), ROUNDING);
                if (employer.isPositive()) {
                    dues.add(new Due(in.taxFundId(), employer, BASIS_EMPLOYER_COMMISSION, c.driverId(), null, null));
                    toTax = min(employer, rest);
                    rest = rest.minus(toTax);
                    add(funded, in.taxFundId(), toTax, BASIS_EMPLOYER_COMMISSION);
                    backlog.merge(in.taxFundId(), employer.minus(toTax), Money::plus);
                    payrollShare = payrollShare.plus(employer);
                }
            }
            splits.add(new CollectionSplit(c.driverId(), c.vehicleId(), received, toPayroll, toTax, rest));
            if (c.vehicleId() == null) {
                common = common.plus(rest);
            } else {
                pots.merge(c.vehicleId(), rest, Money::plus);
                vehicleCollected.merge(c.vehicleId(), received, Money::plus);
                Money share = c.commissionRate() == null ? zero : received.percent(c.commissionRate().value(), ROUNDING);
                Money charges = c.employerRate() == null ? zero : share.percent(c.employerRate().value(), ROUNDING);
                vehiclePayroll.merge(c.vehicleId(), share.plus(charges), Money::plus);
            }
        }

        // provisions en pourcentage : dûs de ce lot (sur le versé, ou sur le versé après salaires et charges)
        Money net = collected.minus(payrollShare);
        if (net.isNegative()) {
            net = zero;
        }
        for (ProvisionTarget p : in.provisions()) {
            AllocationRule r = p.rule();
            if (!r.active() || r.basis() == null || !r.basis().isPercentage() || r.rate() == null) {
                continue;
            }
            Money base;
            if (p.vehicleId() == null) {
                base = r.basis() == AllocationBasis.COLLECTIONS_PERCENT ? collected : net;
            } else {
                // provision d'un véhicule : sur ses seuls versements (ou ses versements après commissions et charges)
                Money own = vehicleCollected.getOrDefault(p.vehicleId(), zero);
                base = r.basis() == AllocationBasis.COLLECTIONS_PERCENT ? own
                        : max(zero, own.minus(vehiclePayroll.getOrDefault(p.vehicleId(), zero)));
            }
            Money due = base.percent(r.rate().value(), ROUNDING);
            if (due.isPositive()) {
                dues.add(new Due(p.fundId(), due, "fund.basis." + r.basis().name(), null, null, null));
                backlog.merge(p.fundId(), due, Money::plus);
            }
        }

        // 2. emprunts liés à des véhicules : seulement dans les pots de leurs véhicules
        List<LoanTarget> loans = in.loanFundId() == null ? List.of() : in.loans();
        for (LoanTarget l : loans) {
            if (l.vehicleIds().isEmpty()) {
                continue;
            }
            for (Long vehicle : new TreeMap<>(pots).keySet()) {
                if (!l.vehicleIds().contains(vehicle)) {
                    continue;
                }
                Money owed = loanBacklog.getOrDefault(l.loanId(), zero);
                Money take = min(owed, pots.get(vehicle));
                if (take.isPositive()) {
                    pots.merge(vehicle, take.negate(), Money::plus);
                    loanBacklog.merge(l.loanId(), take.negate(), Money::plus);
                    add(funded, in.loanFundId(), take, BASIS_LOAN, l.loanId());
                }
            }
        }
        // 2 bis. provisions d'un véhicule : seulement dans le pot de leur véhicule (jamais dans le pot commun)
        for (ProvisionTarget p : in.provisions()) {
            if (p.vehicleId() == null || !pots.containsKey(p.vehicleId())) {
                continue;
            }
            Money take = min(backlog.getOrDefault(p.fundId(), zero), pots.get(p.vehicleId()));
            if (take.isPositive()) {
                pots.merge(p.vehicleId(), take.negate(), Money::plus);
                backlog.merge(p.fundId(), take.negate(), Money::plus);
                add(funded, p.fundId(), take, p.rule().basis() == null ? BASIS_DUES : "fund.basis." + p.rule().basis().name());
            }
        }
        for (Money rest : pots.values()) {
            common = common.plus(rest);
        }

        // 3. pot commun : Salaires → Taxes → emprunts sans véhicule → provisions ; le reste au propriétaire
        common = fill(funded, backlog, in.payrollFundId(), BASIS_DUES, common, zero);
        common = fill(funded, backlog, in.taxFundId(), BASIS_DUES, common, zero);
        for (LoanTarget l : loans) {
            if (l.vehicleIds().isEmpty()) {
                Money take = min(loanBacklog.getOrDefault(l.loanId(), zero), common);
                if (take.isPositive()) {
                    loanBacklog.merge(l.loanId(), take.negate(), Money::plus);
                    add(funded, in.loanFundId(), take, BASIS_LOAN, l.loanId());
                    common = common.minus(take);
                }
            }
        }
        for (ProvisionTarget p : in.provisions()) {
            if (p.vehicleId() != null) {
                continue;
            }
            String basis = p.rule().basis() == null ? BASIS_DUES : "fund.basis." + p.rule().basis().name();
            common = fill(funded, backlog, p.fundId(), basis, common, zero);
        }

        List<Funding> fundings = new ArrayList<>();
        Money total = zero;
        for (Map.Entry<String, Money> e : funded.entrySet()) {
            if (e.getValue().isPositive()) {
                String[] key = e.getKey().split("\\|", 3);
                fundings.add(new Funding(Long.parseLong(key[0]), e.getValue(), key[1],
                        key[2].isEmpty() ? null : Long.valueOf(key[2])));
                total = total.plus(e.getValue());
            }
        }
        Map<Long, Money> after = positives(backlog);
        Map<Long, Money> loansAfter = positives(loanBacklog);
        if (in.loanFundId() != null && !loansAfter.isEmpty()) {
            Money sum = zero;
            for (Money m : loansAfter.values()) {
                sum = sum.plus(m);
            }
            after.merge(in.loanFundId(), sum, Money::plus);
        }
        return new Result(collected, List.copyOf(dues), List.copyOf(fundings), total, collected.minus(total),
                after, loansAfter, List.copyOf(splits));
    }

    private static Map<Long, Money> positives(Map<Long, Money> map) {
        Map<Long, Money> result = new LinkedHashMap<>();
        if (map != null) {
            map.forEach((key, amount) -> {
                if (amount != null && amount.isPositive()) {
                    result.put(key, amount);
                }
            });
        }
        return result;
    }

    private static Money fill(Map<String, Money> funded, Map<Long, Money> backlog, long fundId, String basis,
                              Money available, Money zero) {
        Money owed = backlog.getOrDefault(fundId, zero);
        Money take = min(owed, available);
        if (!take.isPositive()) {
            return available;
        }
        backlog.merge(fundId, take.negate(), Money::plus);
        add(funded, fundId, take, basis);
        return available.minus(take);
    }

    // ------------------------------------------------------------------ parts fixes d'un jour

    /**
     * Salarié payé un fixe (chauffeur au fixe ou fixe + commission, employé), le mois du jour.
     *
     * @param monthlySalary   son fixe mensuel
     * @param monthlyEmployer les charges patronales de ce fixe ({@code PayrollCalculator.employerCharges})
     */
    public record FixedPayee(Long driverId, Long employeeId, String name, Money monthlySalary, Money monthlyEmployer) {
    }

    /**
     * Un emprunt et le total de ses échéances du mois (capital + intérêts + assurance) : il n'est dû que le mois où
     * tombe une échéance, par part du jour de ce mois.
     */
    public record LoanDue(long loanId, Money monthInstalment) {
    }

    /** @param loanFundId le GL Emprunts, null sans lui (les échéances ne sont alors dues à aucune enveloppe) */
    public record FixedInput(LocalDate day, long payrollFundId, long taxFundId, Long loanFundId,
                             List<FixedPayee> payees, List<CompanyTax> taxes, List<LoanDue> loans,
                             List<ProvisionTarget> provisions, int vehiclesInService, CurrencyUnit currency) {
    }

    /**
     * Dûs d'un jour calendaire, qu'il y ait eu des versements ou non : part du jour des fixes et de leurs charges, des
     * taxes de l'entreprise, des échéances du mois et des provisions fixes. Une période entière donne exactement ses
     * montants (arrondi cumulatif).
     */
    public static List<Due> fixedDues(FixedInput in) {
        List<Due> dues = new ArrayList<>();
        for (FixedPayee p : in.payees()) {
            addDue(dues, in.payrollFundId(), dailyShare(p.monthlySalary(), in.day()), BASIS_FIXED_SALARY,
                    p.driverId(), p.employeeId(), p.name());
            if (p.monthlyEmployer() != null) {
                addDue(dues, in.taxFundId(), dailyShare(p.monthlyEmployer(), in.day()), BASIS_EMPLOYER_FIXED,
                        p.driverId(), p.employeeId(), p.name());
            }
        }
        for (CompanyTax t : in.taxes()) {
            if (t.active() && t.amount() != null && t.periodicity() != null) {
                addDue(dues, in.taxFundId(), periodShare(t.amount(), t.periodicity(), in.day()), BASIS_COMPANY_TAX,
                        null, null, t.name());
            }
        }
        if (in.loanFundId() != null) {
            for (LoanDue l : in.loans()) {
                Money share = dailyShare(l.monthInstalment(), in.day());
                if (share.isPositive()) {
                    dues.add(new Due(in.loanFundId(), share, BASIS_LOAN, null, null, l.loanId(), null));
                }
            }
        }
        for (ProvisionTarget p : in.provisions()) {
            AllocationRule r = p.rule();
            if (!r.active() || r.basis() == null || r.amount() == null) {
                continue;
            }
            Money amount = switch (r.basis()) {
                case FIXED_MONTHLY -> dailyShare(r.amount(), in.day());
                // une provision d'un véhicule compte ce seul véhicule
                case FIXED_MONTHLY_PER_VEHICLE -> dailyShare(r.amount().times(p.vehicleId() != null ? 1
                        : Math.max(0, in.vehiclesInService())), in.day());
                default -> Money.zero(in.currency());
            };
            addDue(dues, p.fundId(), amount, "fund.basis." + r.basis().name(), null, null, null);
        }
        return List.copyOf(dues);
    }

    /** Part du jour d'un montant mensuel (arrondi cumulatif : un mois complet donne exactement le montant). */
    public static Money dailyShare(Money monthly, LocalDate day) {
        return Money.of(cumulative(monthly.minor(), day.getDayOfMonth(), day.lengthOfMonth())
                - cumulative(monthly.minor(), day.getDayOfMonth() - 1, day.lengthOfMonth()), monthly.currency());
    }

    /** Part du jour d'un montant dû par mois, trimestre ou année civils (arrondi cumulatif sur la période). */
    public static Money periodShare(Money amount, TaxPeriodicity periodicity, LocalDate day) {
        LocalDate start = switch (periodicity) {
            case MONTHLY -> day.withDayOfMonth(1);
            case QUARTERLY -> day.with(IsoFields.DAY_OF_QUARTER, 1);
            case YEARLY -> day.withDayOfYear(1);
        };
        LocalDate end = switch (periodicity) {
            case MONTHLY -> start.plusMonths(1);
            case QUARTERLY -> start.plusMonths(3);
            case YEARLY -> start.plusYears(1);
        };
        int days = (int) ChronoUnit.DAYS.between(start, end);
        int index = (int) ChronoUnit.DAYS.between(start, day) + 1;
        return Money.of(cumulative(amount.minor(), index, days) - cumulative(amount.minor(), index - 1, days),
                amount.currency());
    }

    /** Provision au kilomètre pour {@code km} kilomètres parcourus (0 si la règle n'est pas au km). */
    public static Money perKm(AllocationRule rule, long km, CurrencyUnit currency) {
        if (rule == null || !rule.active() || rule.basis() != AllocationBasis.PER_KM || rule.amount() == null || km <= 0) {
            return Money.zero(currency);
        }
        return rule.amount().times(km);
    }

    // ------------------------------------------------------------------ régularisation d'un bulletin

    /**
     * Ce qu'une enveloppe aurait dû recevoir pour un bulletin, face au réel.
     *
     * @param gap réel − estimé : positif, l'enveloppe doit encore recevoir ; négatif, elle a reçu trop
     */
    public record Regularisation(long fundId, Money estimated, Money actual, Money gap) {
    }

    /**
     * Régularisation d'un bulletin validé (ADR SaaS-010) :
     * <ul>
     *   <li>Salaires doit couvrir le net payé et les avances récupérées (déjà payées par Salaires) ; les retenues
     *       (CNSS salariale, ITS) passent aux Taxes ; les manquants et autres dettes récupérés sont de l'argent du
     *       propriétaire, pas des Salaires. Estimé : les dûs Salaires du salarié sur le mois.</li>
     *   <li>Taxes doit couvrir les charges patronales du bulletin. Estimé : les dûs « charges » du salarié sur le mois.
     *       Les retenues s'y ajoutent à part (ni estimées ni écart).</li>
     * </ul>
     *
     * @param gross              brut du bulletin
     * @param withheld           retenues salariales + ITS
     * @param shortageAndDebts   manquants et autres dettes récupérées
     * @param employerCharges    charges patronales du bulletin
     */
    public static List<Regularisation> regularise(long payrollFundId, long taxFundId, Money estimatedPayroll,
                                                  Money estimatedEmployer, Money gross, Money withheld,
                                                  Money shortageAndDebts, Money employerCharges) {
        Money payrollActual = gross.minus(shortageAndDebts);
        // les dûs Salaires estimaient le brut entier ; les retenues partent aux Taxes, hors écart
        return List.of(
                new Regularisation(payrollFundId, estimatedPayroll, payrollActual, payrollActual.minus(estimatedPayroll)),
                new Regularisation(taxFundId, estimatedEmployer, employerCharges,
                        employerCharges.minus(estimatedEmployer)));
    }

    // ------------------------------------------------------------------ helpers

    private static long cumulative(long amount, int index, int days) {
        return BigDecimal.valueOf(amount).multiply(BigDecimal.valueOf(index))
                .divide(BigDecimal.valueOf(days), 0, ROUNDING).longValueExact();
    }

    private static Money max(Money a, Money b) {
        return a.compareTo(b) >= 0 ? a : b;
    }

    private static Money min(Money a, Money b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    private static void add(Map<String, Money> funded, long fundId, Money amount, String basis) {
        add(funded, fundId, amount, basis, null);
    }

    private static void add(Map<String, Money> funded, long fundId, Money amount, String basis, Long loanId) {
        if (amount != null && amount.isPositive()) {
            funded.merge(fundId + "|" + basis + "|" + (loanId == null ? "" : loanId), amount, Money::plus);
        }
    }

    private static void addDue(List<Due> dues, long fundId, Money amount, String basis, Long driverId, Long employeeId,
                               String label) {
        if (amount != null && amount.isPositive()) {
            dues.add(new Due(fundId, amount, basis, driverId, employeeId, label));
        }
    }

    /** Somme par enveloppe d'une liste de dûs. */
    public static Map<Long, Money> byFund(List<Due> dues, CurrencyUnit currency) {
        Map<Long, Money> sums = new HashMap<>();
        for (Due d : dues) {
            sums.merge(d.fundId(), d.amount(), Money::plus);
        }
        return sums;
    }
}
