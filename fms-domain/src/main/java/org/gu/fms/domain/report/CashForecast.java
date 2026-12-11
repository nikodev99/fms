package org.gu.fms.domain.report;

import java.util.ArrayList;
import java.util.List;

/**
 * Prévision de trésorerie simple (ADR SaaS-009, Standard) : « aurai-je assez d'argent le mois prochain ? ». On part de
 * la trésorerie consolidée d'aujourd'hui, on ajoute ce qui doit rentrer et on retire ce qui doit sortir jusqu'à la fin
 * du mois en cours, puis sur le mois prochain. Rien n'est inventé : chaque ligne vient d'une donnée de l'application
 * (planning des versements, taux de recouvrement récent, échéances d'emprunt, salaires, moyenne des dépenses).
 * La prévision avancée (scénarios, plusieurs mois) est Premium.
 */
public final class CashForecast {

    /** Marge sous laquelle le mois prochain est « juste » : 10 % des sorties prévues. */
    static final long TIGHT_BP = 1_000;

    private CashForecast() {
    }

    public enum Verdict {
        /** La trésorerie reste positive avec une marge. */
        ENOUGH,
        /** Positive mais sous 10 % des sorties prévues du mois. */
        TIGHT,
        /** Négative à la fin d'un des deux mois. */
        SHORT
    }

    /**
     * Ce qu'on attend sur une période (unités mineures, positifs).
     *
     * @param plannedCollections attendu planifié des chauffeurs (affectations, objectifs, jours de repos)
     * @param recoveryBp         taux de recouvrement récent appliqué au planifié (10 000 = 100 %)
     * @param salaries           salaires à payer (validés non payés, puis estimation du mois)
     * @param loanInstalments    échéances d'emprunt dues
     * @param usualExpenses      dépenses habituelles (moyenne des derniers mois, hors salaires et emprunts)
     */
    public record Period(String month, long plannedCollections, long recoveryBp, long salaries, long loanInstalments,
                         long usualExpenses) {
    }

    public record Line(String key, long amount) {
    }

    /** {@code opening} : trésorerie au début de la période ; {@code closing} : à la fin. */
    public record PeriodResult(String month, long opening, long collections, long outflows, long closing,
                               List<Line> lines) {
    }

    public record Result(long today, PeriodResult current, PeriodResult next, Verdict verdict) {
    }

    public static Result forecast(long consolidated, Period rest, Period next) {
        PeriodResult first = period(consolidated, rest);
        PeriodResult second = period(first.closing(), next);
        Verdict verdict;
        if (first.closing() < 0 || second.closing() < 0) {
            verdict = Verdict.SHORT;
        } else if (second.outflows() > 0
                && second.closing() * 10_000L < second.outflows() * TIGHT_BP) {
            verdict = Verdict.TIGHT;
        } else {
            verdict = Verdict.ENOUGH;
        }
        return new Result(consolidated, first, second, verdict);
    }

    static PeriodResult period(long opening, Period p) {
        long collections = expectedCollections(p.plannedCollections(), p.recoveryBp());
        List<Line> lines = new ArrayList<>();
        lines.add(new Line("forecast.collections", collections));
        lines.add(new Line("forecast.salaries", -p.salaries()));
        lines.add(new Line("forecast.loans", -p.loanInstalments()));
        lines.add(new Line("forecast.expenses", -p.usualExpenses()));
        long outflows = p.salaries() + p.loanInstalments() + p.usualExpenses();
        return new PeriodResult(p.month(), opening, collections, outflows, opening + collections - outflows,
                List.copyOf(lines));
    }

    /** Planifié × taux (arrondi au franc), le taux plafonné à 100 % : on ne prévoit pas plus que le planning. */
    public static long expectedCollections(long planned, long recoveryBp) {
        long bp = Math.max(0, Math.min(10_000, recoveryBp));
        return java.math.BigDecimal.valueOf(planned).multiply(java.math.BigDecimal.valueOf(bp))
                .divide(java.math.BigDecimal.valueOf(10_000), 0, java.math.RoundingMode.HALF_UP).longValueExact();
    }
}
