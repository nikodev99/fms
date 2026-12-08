package org.gu.fms.server.doc;

import java.time.Instant;

/** A document's file without its content (lists, views). */
public record DocumentFileInfo(Long documentId, Long fileId, String name, String contentType, long sizeBytes, Instant addedAt) {
}
