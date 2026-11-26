package org.gu.fms.domain.finance;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Objects;

/**
 * Période de clôture d'un compte : du {@code start} au {@code end} inclus.
 * <p>
 * Les clôtures s'enchaînent sans trou : la première période commence au démarrage du compte (date de démarrage de
 * l'application, ou ouverture du compte si elle est postérieure) ; chaque période suivante commence le lendemain de
 * la dernière clôture. Sa fin dépend de la fréquence en vigueur : le jour même, le dimanche de la semaine, le dernier
 * jour du mois. Changer de fréquence ne touche pas aux périodes déjà clôturées.
 */
public record ClosingPeriod(LocalDate start, LocalDate end) {

    public ClosingPeriod {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("Période inversée : " + start + " → " + end);
        }
    }

    /**
     * Prochaine période à clôturer.
     *
     * @param accountStart     premier jour du compte dans l'application
     * @param lastClosedEnd    fin de la dernière clôture en vigueur, ou null s'il n'y en a pas
     */
    public static ClosingPeriod next(LocalDate accountStart, LocalDate lastClosedEnd, ClosingFrequency frequency) {
        LocalDate start = lastClosedEnd == null || lastClosedEnd.isBefore(accountStart) ? accountStart
                : lastClosedEnd.plusDays(1);
        return new ClosingPeriod(start, endOf(start, frequency));
    }

    /** Dernier jour de la période (selon la fréquence) qui contient {@code day}. */
    public static LocalDate endOf(LocalDate day, ClosingFrequency frequency) {
        return switch (frequency) {
            case DAY -> day;
            case WEEK -> day.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
            case MONTH -> day.with(TemporalAdjusters.lastDayOfMonth());
        };
    }

    public boolean singleDay() {
        return start.equals(end);
    }

    /** Clôturable : la période est terminée ou se termine aujourd'hui. */
    public boolean closableOn(LocalDate today) {
        return !end.isAfter(today);
    }

    public boolean contains(LocalDate day) {
        return !day.isBefore(start) && !day.isAfter(end);
    }
}
