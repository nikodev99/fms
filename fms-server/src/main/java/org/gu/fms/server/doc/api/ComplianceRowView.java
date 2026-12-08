package org.gu.fms.server.doc.api;

import org.gu.fms.domain.document.DocumentStatus;
import org.gu.fms.domain.document.DocumentType;

import java.util.List;

/**
 * One line of the document follow-up: an owner (vehicle in the fleet, driver not gone), a type (every mandatory one,
 * plus optional types that have a current document), its current document or none.
 *
 * @param ownerInService vehicle ACTIVE / driver ACTIVE: an expired document is then a critical alert
 * @param vehicleIds     the vehicle itself, or those the driver drives today (a driver's licence counts for them)
 * @param vehicleLabel   their registrations, comma-separated (empty for a driver without a current assignment)
 * @param daysLeft       days before expiry (negative = expired); null without expiry or without document
 */
public record ComplianceRowView(String key, DocumentType.DocumentSubject subject, long ownerId, String ownerLabel,
                                boolean ownerInService, List<Long> vehicleIds, String vehicleLabel, long typeId,
                                String typeName, boolean mandatory, DocumentView document, DocumentStatus status,
                                Long daysLeft) {
}
