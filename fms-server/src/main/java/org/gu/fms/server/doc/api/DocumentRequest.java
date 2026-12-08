package org.gu.fms.server.doc.api;

import org.gu.fms.domain.document.DocumentType.DocumentSubject;
import org.gu.fms.server.platform.crud.VersionedRequest;

import java.time.LocalDate;

/**
 * Body of POST /api/documents (new current document), PUT /api/documents/{id} (details of a document: type and owner
 * must stay the stored ones) and POST /api/documents/{id}/renew (the new document; {@code version} = the version of
 * the document being replaced).
 *
 * @param ownerId   vehicle or driver, by {@code subject}
 * @param expiresOn null for a document without expiry
 */
public record DocumentRequest(Long version, Long typeId, DocumentSubject subject, Long ownerId, String number,
                              String issuer, LocalDate issuedOn, LocalDate expiresOn, String notes)
        implements VersionedRequest {
}
