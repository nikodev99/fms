package org.gu.fms.domain.opening;

/** Une reprise erronée s'annule (motif obligatoire) ; elle n'est jamais supprimée. */
public enum OpeningStatus {
    VALID,
    CANCELLED
}
