package org.gu.fms.domain.collection;

/** Origine d'un mouvement au compte chauffeur. */
public enum LedgerSource {
    DAILY_POINT,
    REGULARISATION,
    ADVANCE,
    ADVANCE_REPAYMENT,
    PAYROLL,
    MANUAL,
    /** Reprise d'ouverture (source_id = reprise). */
    OPENING,
    /** Caution imputée sur la dette (source_id = mouvement de caution). */
    DEPOSIT
}
