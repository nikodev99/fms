package org.gu.fms.server.doc.api;

import org.gu.fms.domain.document.DocumentType.DocumentSubject;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** A document with its files (name, type, size: the content is downloaded separately). Also, the audit snapshot. */
public record DocumentView(long id, long version, long typeId, String typeName, DocumentSubject subject, long ownerId,
                           String ownerLabel, String number, String issuer, LocalDate issuedOn, LocalDate expiresOn,
                           Long replacesId, boolean current, String notes, List<FileView> files, Instant createdAt,
                           Long transactionId) {

    public record FileView(long id, String name, String contentType, long size, Instant addedAt) {
    }
}
