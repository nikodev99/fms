package org.gu.fms.desktop.features.finance;

import org.gu.fms.domain.finance.CashClosing;
import org.gu.fms.domain.finance.ClosingFigures;
import org.gu.fms.domain.finance.FinancialAccount;
import org.gu.fms.domain.finance.ClosingPeriod;
import org.gu.fms.domain.money.Money;

/**
 * Ligne de l'écran Clôture : un compte, sa prochaine période à clôturer et sa dernière clôture.
 *
 * @param period      prochaine période à clôturer ; null tant que la date de démarrage n'est pas choisie
 * @param figures     chiffres de cette période (jusqu'à aujourd'hui si elle n'est pas terminée) ; null sans période
 * @param last        dernière clôture en vigueur du compte (seule re-ouvrable) ; null s'il n'y en a pas
 * @param late        nombre de périodes terminées et non clôturées (0 = à jour)
 * @param actual      solde compté saisi (formulaire de clôture)
 * @param explanation explication de l'écart saisie (formulaire de clôture)
 */
public record ClosingRow(
        FinancialAccount account,
        ClosingPeriod period,
        ClosingFigures figures,
        CashClosing last,
        State state,
        int late,
        Money actual,
        String explanation) {

    public enum State {
        /** Date de démarrage pas encore choisie. */
        NOT_STARTED,
        /** La période est terminée (ou se termine aujourd'hui) : à clôturer. */
        DUE,
        /** La période est en cours : rien à clôturer pour le moment. */
        RUNNING
    }

    public boolean due() {
        return state == State.DUE;
    }

    public ClosingRow withInput(Money newActual, String newExplanation) {
        return new ClosingRow(account, period, figures, last, state, late, newActual, newExplanation);
    }
}
