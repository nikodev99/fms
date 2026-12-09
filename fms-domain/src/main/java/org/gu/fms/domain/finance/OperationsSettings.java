package org.gu.fms.domain.finance;

import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Point de départ de l'application et rythme des clôtures (Paramètres › Démarrage et clôtures).
 *
 * @param startDate date de démarrage : premier jour enregistré dans l'application (soldes d'ouverture des comptes à
 *                  cette date, premier jour où des versements sont attendus, première période de clôture). Aucune
 *                  opération ne peut être datée avant. Null tant que le propriétaire ne l'a pas choisie : rien n'est
 *                  alors attendu ni clôturable.
 * @param frequency fréquence des clôtures de caisse
 */
public record OperationsSettings(LocalDate startDate, ClosingFrequency frequency) {

    public boolean started() {
        return startDate != null;
    }

    /** Vrai si {@code day} est couvert par l'application (date de démarrage renseignée et atteinte). */
    public boolean covers(LocalDate day) {
        return startDate != null && !day.isBefore(startDate);
    }

    /**
     * Premier mois de paie traité dans l'application : le mois de la date de démarrage (décision du 09/12/2026). Un
     * chauffeur qui commence avec l'activité est payé à la fin de ce mois : sa commission porte sur les versements
     * reçus depuis le démarrage, son fixe est au prorata des jours (PayrollCalculator.fixedDays). Null sans date de
     * démarrage.
     */
    public YearMonth firstPayrollMonth() {
        if (startDate == null) {
            return null;
        }
        return YearMonth.from(startDate);
    }
}
