package org.gu.fms.server.platform.files;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.time.Instant;

/**
 * A file kept in the database (company logo today, documents later), like the desktop's {@code FileStore}: it is
 * read only through the application, never through a public URL. A stored file never changes; replacing it means
 * storing a new one and deleting the old row.
 */
@Entity
@Immutable
@Table(name = "stored_file")
public class StoredFileEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false)
    private Long organisationId;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(nullable = false, length = 64)
    private String sha256;

    @Column(nullable = false)
    private byte[] content;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected StoredFileEntity() {
    }

    public StoredFileEntity(long organisationId, String name, String contentType, byte[] content, String sha256,
                            Instant now) {
        this.organisationId = organisationId;
        this.name = name;
        this.contentType = contentType;
        this.sizeBytes = content.length;
        this.content = content;
        this.sha256 = sha256;
        this.createdAt = now;
    }

    public Long getId() { return id; }
    public Long getOrganisationId() { return organisationId; }
    public String getName() { return name; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public String getSha256() { return sha256; }
    public byte[] getContent() { return content; }
}
