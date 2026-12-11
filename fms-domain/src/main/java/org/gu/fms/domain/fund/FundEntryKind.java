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
    TRANSFER
}
