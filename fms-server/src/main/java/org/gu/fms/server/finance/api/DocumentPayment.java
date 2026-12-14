package org.gu.fms.server.finance.api;

import org.gu.fms.domain.document.DocumentType.DocumentSubject;

import java.time.LocalDate;

/**
 * The document an outflow pays (ADR SaaS-014): one of the document types listed for the transaction's vehicle
 * (subject VEHICLE) or driver (DRIVER). The current document of that type is renewed with these dates (or the first one
 * created), and records the transaction.
 *
 * @param number    the new document's number; blank keeps the current one's
 * @param issuedOn  start of the new document; null = the transaction's date
 * @param expiresOn its expiry; null for a document without expiry
 */
public record DocumentPayment(Long typeId, DocumentSubject subject, String number, LocalDate issuedOn,
                              LocalDate expiresOn) {
}
