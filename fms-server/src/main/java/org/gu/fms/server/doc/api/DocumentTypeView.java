package org.gu.fms.server.doc.api;

import org.gu.fms.domain.document.DocumentType;

public record DocumentTypeView(long id, long version, String name, DocumentType.DocumentSubject subject, boolean mandatory, boolean active) {
}
