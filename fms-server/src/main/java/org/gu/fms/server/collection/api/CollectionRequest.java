package org.gu.fms.server.collection.api;

import org.gu.fms.server.platform.crud.VersionedRequest;

import java.time.LocalDate;

/**
 * Body of POST /api/collections and PUT /api/collections/{id}. A PUT is only possible for today's collection, before
 * the daily point and the closing, with a reason; otherwise a credit note is issued.
 *
 * @param amount minor units
 */
public record CollectionRequest(Long version, LocalDate date, Long driverId, Long vehicleId, Long accountId,
                                Long amount, String reason, String notes) implements VersionedRequest {
}
