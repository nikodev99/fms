package org.gu.fms.domain.fund;

/** Mouvement d'un GL. */
public enum FundEntryKind {
    /** Part des versements d'un jour validé (ou des kilomètres relevés) mise de côté selon les règles. */
    ALLOCATION,
    /** Sortie réelle payée par ce GL. */
    SPENDING,
    /** Contre-passation d'une sortie payée par ce GL : l'argent revient. */
    REVERSAL,
    /** Transfert décidé par le propriétaire, depuis ou vers un autre GL (ou le sien). */
    TRANSFER,
    /**
     * Retenues d'un bulletin validé (CNSS salariale, ITS) : passent des Salaires aux Taxes, qui les reverseront
     * (− sur Salaires, + sur Taxes ; l'inverse à l'annulation du bulletin).
     */
    WITHHOLDING,
    /**
     * Surplus d'une enveloppe après la régularisation d'un bulletin (estimation &gt; réel) : rendu au propriétaire (−) ;
     * repris (+) si le bulletin est annulé.
     */
    RELEASE
}
