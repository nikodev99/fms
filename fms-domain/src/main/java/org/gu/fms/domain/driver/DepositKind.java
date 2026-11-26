package org.gu.fms.domain.driver;

/** Mouvement de caution d'un chauffeur. */
public enum DepositKind {
    /** Caution détenue à la date de démarrage (reprise d'ouverture, sans trésorerie). */
    OPENING,
    /** Caution reçue : entrée de trésorerie, dette envers le chauffeur, jamais une recette. */
    RECEIVED,
    /** Caution restituée : sortie de trésorerie. */
    RETURNED,
    /** Caution imputée sur une dette du chauffeur (approbation du propriétaire, sans trésorerie). */
    APPLIED
}
