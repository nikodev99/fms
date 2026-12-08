package org.gu.fms.server.collection.api;

import org.gu.fms.domain.collection.CollectionKind;
import org.gu.fms.domain.collection.CollectionStatus;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A collection or a credit note.
 *
 * @param originId     for a credit note: the collection it cancels
 * @param creditNoteId for a credited collection: its credit note
 * @param lockReason   message key telling why it cannot be changed directly (credit note, credited, past day,
 *                     pointed, closed), or null when today's change is still possible
 */
public record CollectionView(long id, long version, LocalDate date, Instant recordedAt, long driverId,
                             String driverName, long vehicleId, String registration, long accountId,
                             String accountName, long amount, CollectionKind kind, CollectionStatus status,
                             Long originId, Long creditNoteId, String cashier, String reason, String notes,
                             String lockReason, String currency) {
}
