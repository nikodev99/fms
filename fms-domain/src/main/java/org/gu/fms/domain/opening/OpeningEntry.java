package org.gu.fms.domain.opening;

import org.gu.fms.domain.money.Money;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Reprise d'ouverture : un solde qui existait à la date de démarrage (dette d'un chauffeur, avance, caution,
 * réparations d'un véhicule). Toujours datée de la date de démarrage ; aucune transaction de trésorerie.
 *
 * @param amount montant positif ; son effet dépend de {@link OpeningKind}
 */
public record OpeningEntry(
        Long id,
        long version,
        OpeningKind kind,
        LocalDate date,
        Long driverId,
        Long vehicleId,
        Money amount,
        String label,
        OpeningStatus status,
        String cancelReason,
        String userName,
        Instant recordedAt) {

    public boolean isNew() {
        return id == null;
    }

    public boolean isValid() {
        return status == OpeningStatus.VALID;
    }

    public OpeningEntry withIdentity(long newId, long newVersion) {
        return new OpeningEntry(newId, newVersion, kind, date, driverId, vehicleId, amount, label, status, cancelReason,
                userName, recordedAt);
    }

    public OpeningEntry recorded(LocalDate startDate, String normalizedLabel, String user, Instant at) {
        return new OpeningEntry(id, version, kind, startDate, kind != null && kind.forDriver() ? driverId : null,
                kind == OpeningKind.REPAIRS ? vehicleId : null, amount, normalizedLabel, OpeningStatus.VALID, null, user,
                at);
    }

    public OpeningEntry cancelled(String reason) {
        return new OpeningEntry(id, version, kind, date, driverId, vehicleId, amount, label, OpeningStatus.CANCELLED,
                reason, userName, recordedAt);
    }
}
