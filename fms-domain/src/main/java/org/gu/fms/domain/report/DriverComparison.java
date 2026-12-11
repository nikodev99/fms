package org.gu.fms.domain.report;

import org.gu.fms.domain.collection.CalendarState;
import org.gu.fms.domain.collection.CollectionCalendar;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Comparaison des chauffeurs sur une période (ADR SaaS-009, Standard), à partir du calendrier des versements (qui reste
 * Basic) : taux de recouvrement, régularité, et projection à la fin de la période quand elle n'est pas finie.
 * <ul>
 *   <li>Régularité = journées versées en entier ÷ journées jugées (entier + partiel + manqué). L'exempté, le repos et
 *       le jour en cours ne comptent pas.</li>
 *   <li>Projection : versé à ce jour + attendu planifié des jours à venir × taux de recouvrement à ce jour (le
 *       chauffeur garde son rythme). Sans attendu à ce jour, l'attendu à venir est projeté tel quel.</li>
 * </ul>
 */
public final class DriverComparison {

    private DriverComparison() {
    }

    /**
     * @param rateBp            versé ÷ attendu à ce jour, null sans attendu
     * @param regularityBp      journées entières ÷ journées jugées, null sans journée jugée
     * @param projectedExpected attendu sur toute la période (à ce jour + planifié)
     * @param projectedReceived versé projeté à la fin de la période
     * @param rank              1 = meilleur taux (puis meilleure régularité, puis plus versé)
     */
    public record Row(Long driverId, String name, long expected, long received, long missing, Long rateBp,
                      int fullDays, int partialDays, int missedDays, int exemptDays, Long regularityBp,
                      long projectedExpected, long projectedReceived, int rank) {
    }

    public static List<Row> compare(List<CollectionCalendar.DriverRow> rows, LocalDate today) {
        List<Row> result = new ArrayList<>();
        for (CollectionCalendar.DriverRow r : rows) {
            int full = 0;
            int partial = 0;
            int missed = 0;
            int exempt = 0;
            long futureExpected = 0;
            for (CollectionCalendar.Cell c : r.cells()) {
                if (c.date().isAfter(today) || c.state() == CalendarState.PENDING) {
                    futureExpected += c.expected();
                    continue;
                }
                switch (c.state()) {
                    case FULL -> full++;
                    case PARTIAL -> partial++;
                    case MISSED -> missed++;
                    case EXEMPT -> exempt++;
                    default -> { }
                }
            }
            int judged = full + partial + missed;
            Long regularity = judged == 0 ? null : VehicleProfitability.ratioBp(full, judged);
            long projected = r.expected() == 0 ? r.received() + futureExpected
                    : r.received() + java.math.BigDecimal.valueOf(futureExpected)
                    .multiply(java.math.BigDecimal.valueOf(r.received()))
                    .divide(java.math.BigDecimal.valueOf(r.expected()), 0, java.math.RoundingMode.HALF_UP)
                    .longValueExact();
            result.add(new Row(r.driverId(), r.label(), r.expected(), r.received(), r.missing(), r.rateBp(), full,
                    partial, missed, exempt, regularity, r.expected() + futureExpected, projected, 0));
        }
        Comparator<Row> best = Comparator.comparing((Row x) -> x.rateBp() == null ? Long.MIN_VALUE : x.rateBp())
                .thenComparing(x -> x.regularityBp() == null ? Long.MIN_VALUE : x.regularityBp())
                .thenComparingLong(Row::received)
                .reversed();
        result.sort(best);
        List<Row> ranked = new ArrayList<>();
        for (int i = 0; i < result.size(); i++) {
            Row x = result.get(i);
            ranked.add(new Row(x.driverId(), x.name(), x.expected(), x.received(), x.missing(), x.rateBp(),
                    x.fullDays(), x.partialDays(), x.missedDays(), x.exemptDays(), x.regularityBp(),
                    x.projectedExpected(), x.projectedReceived(), i + 1));
        }
        return List.copyOf(ranked);
    }
}
