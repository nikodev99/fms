package org.gu.fms.domain.opening;

import org.gu.fms.domain.collection.LedgerRubric;

/**
 * Nature d'une reprise d'ouverture : ce qui existait déjà à la date de démarrage et que FMS doit connaître, sans
 * mouvement de trésorerie (l'argent correspondant a circulé avant le démarrage).
 */
public enum OpeningKind {
    /** Manquants de versements cumulés par un chauffeur. */
    SHORTAGE(LedgerRubric.SHORTAGE),
    /** Autres dettes d'un chauffeur (casse, amende payée pour lui…). */
    OTHER_DEBT(LedgerRubric.OTHER_DEBT),
    /** Avances sur salaire déjà versées et pas encore retenues. */
    ADVANCE(LedgerRubric.ADVANCE),
    /** Caution déjà reçue d'un chauffeur et toujours détenue. */
    DEPOSIT(null),
    /** Réparations d'un véhicule payées avant le démarrage (cumul pour le seuil de réparation). */
    REPAIRS(null);

    private final LedgerRubric rubric;

    OpeningKind(LedgerRubric rubric) {
        this.rubric = rubric;
    }

    /** Rubrique du compte chauffeur alimentée, ou null (caution, réparations). */
    public LedgerRubric rubric() {
        return rubric;
    }

    public boolean forDriver() {
        return this != REPAIRS;
    }
}
