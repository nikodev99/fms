package org.gu.fms.domain.loan;

/**
 * État d'une échéance. {@link #SETTLED_BEFORE_START} : échéance d'un emprunt déjà en cours, réglée avant la date de
 * démarrage (reprise d'ouverture) ; son capital est remboursé, mais aucune transaction n'existe dans FMS.
 */
public enum InstalmentStatus {
    DUE,
    PAID,
    CANCELLED,
    SETTLED_BEFORE_START
}
