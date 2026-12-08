package org.gu.fms.server.doc;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Link between a document and one of its stored files (scan, photo). */
@Entity
@Table(name = "document_file")
public class DocumentFileEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Column(name = "document_id", nullable = false, updatable = false)
    private Long documentId;

    @Column(name = "file_id", nullable = false, updatable = false)
    private Long fileId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected DocumentFileEntity() {
    }

    public DocumentFileEntity(long organisationId, long documentId, long fileId, Instant now) {
        this.organisationId = organisationId;
        this.documentId = documentId;
        this.fileId = fileId;
        this.createdAt = now;
    }

    public Long getId() { return id; }
    public Long getDocumentId() { return documentId; }
    public Long getFileId() { return fileId; }
    public Instant getCreatedAt() { return createdAt; }
}
