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
     * Premier mois de paie traité dans l'application : le premier mois entièrement couvert (le mois de la date de
     * démarrage si elle tombe le 1er, sinon le mois suivant). Un mois commencé avant le démarrage se paie hors FMS :
     * ses versements et ses jours de travail ne sont pas tous connus. Null sans date de démarrage.
     */
    public YearMonth firstPayrollMonth() {
        if (startDate == null) {
            return null;
        }
        YearMonth month = YearMonth.from(startDate);
        return startDate.getDayOfMonth() == 1 ? month : month.plusMonths(1);
    }
}
