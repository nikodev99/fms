package org.gu.fms.server.doc;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.document.DocumentType;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.platform.crud.TenantEntity;

import java.time.Instant;

/** Persistence of {@link DocumentType} (Settings › Fleet › Document types). */
@Entity
@Table(name = "document_type")
public class DocumentTypeEntity implements TenantEntity<DocumentType> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(nullable = false, length = 60)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DocumentType.DocumentSubject subject;

    @Column(nullable = false)
    private boolean mandatory = true;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DocumentTypeEntity() {
    }

    public DocumentTypeEntity(Long organisationId, Instant now) {
        this.organisationId = organisationId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    @Override
    public DocumentType toDomain(CurrencyUnit currency) {
        return new DocumentType(id, version, name, subject, mandatory, active);
    }

    @Override
    public void apply(DocumentType t, Instant now) {
        name = t.name();
        subject = t.subject();
        mandatory = t.mandatory();
        active = t.active();
        updatedAt = now;
    }

    @Override
    public Long getId() { return id; }
    @Override
    public Long getOrganisationId() { return organisationId; }
    @Override
    public long getVersion() { return version; }
    public String getName() { return name; }
    public DocumentType.DocumentSubject getSubject() { return subject; }
    public boolean isMandatory() { return mandatory; }
    public boolean isActive() { return active; }
}
