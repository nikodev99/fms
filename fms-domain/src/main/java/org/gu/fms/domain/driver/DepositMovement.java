package org.gu.fms.domain.driver;

import org.gu.fms.domain.collection.LedgerRubric;
import org.gu.fms.domain.money.Money;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Mouvement de caution. Insertion seule : une erreur se corrige par le mouvement inverse (même nature, montant
 * opposé, {@code reversalOfId} renseigné).
 *
 * @param amount        + augmente la caution détenue (reprise, réception) ; − la diminue (restitution, imputation)
 * @param transactionId transaction de trésorerie (réception, restitution), sinon null
 * @param appliedTo     rubrique du compte chauffeur soldée par une imputation, sinon null
 * @param openingId     reprise d'ouverture à l'origine, sinon null
 */
public record DepositMovement(
        Long id,
        long version,
        Long driverId,
        LocalDate date,
        Instant recordedAt,
        DepositKind kind,
        Money amount,
        Long transactionId,
        LedgerRubric appliedTo,
        Long openingId,
        Long reversalOfId,
        String label,
        String userName) {

    public boolean isNew() {
        return id == null;
    }

    public boolean isReversal() {
        return reversalOfId != null;
    }

    public DepositMovement withIdentity(long newId, long newVersion) {
        return new DepositMovement(newId, newVersion, driverId, date, recordedAt, kind, amount, transactionId, appliedTo,
                openingId, reversalOfId, label, userName);
    }
}
