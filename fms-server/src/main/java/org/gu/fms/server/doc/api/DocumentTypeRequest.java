package org.gu.fms.server.doc.api;

import org.gu.fms.domain.document.DocumentType;
import org.gu.fms.server.platform.crud.VersionedRequest;

/** Body of POST /api/document-types and PUT /api/document-types/{id}; mandatory and active default to true. */
public record DocumentTypeRequest(Long version, String name, DocumentType.DocumentSubject subject, Boolean mandatory, Boolean active)
        implements VersionedRequest {
}
