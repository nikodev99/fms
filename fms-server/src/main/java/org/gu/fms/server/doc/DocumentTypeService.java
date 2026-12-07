package org.gu.fms.server.doc;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.document.DocumentType;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.doc.api.DocumentTypeRequest;
import org.gu.fms.server.doc.api.DocumentTypeView;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.platform.crud.CrudContext;
import org.gu.fms.server.platform.crud.ReferenceService;
import org.gu.fms.server.platform.crud.TenantRepository;
import org.gu.fms.server.settings.SettingsSection;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/** Document types with an expiry date (instructions §8), same rules as the desktop DocumentTypeService. */
@Service
@Transactional(readOnly = true)
public class DocumentTypeService
        extends ReferenceService<DocumentType, DocumentTypeEntity, DocumentTypeRequest, DocumentTypeView> {

    private final DocumentTypeRepository types;

    public DocumentTypeService(CrudContext ctx, DocumentTypeRepository types) {
        super(ctx);
        this.types = types;
    }

    @Override
    protected String auditType() {
        return "document_type";
    }

    @Override
    protected SettingsSection section() {
        return SettingsSection.FLEET;
    }

    @Override
    protected TenantRepository<DocumentTypeEntity> repository() {
        return types;
    }

    @Override
    protected List<DocumentTypeEntity> findAll(long organisationId) {
        return types.findByOrganisationIdOrderBySubjectAscNameAsc(organisationId);
    }

    @Override
    protected DocumentType toDomain(DocumentTypeRequest r, Long id, long version, CurrencyUnit currency) {
        return new DocumentType(id, version, r.name(), r.subject(), r.mandatory() == null || r.mandatory(),
                r.active() == null || r.active());
    }

    @Override
    protected DocumentType normalize(DocumentType t) {
        return DocumentType.normalize(t);
    }

    @Override
    protected List<FieldError> validate(DocumentType t, OrganizationEntity org) {
        return DocumentType.validate(t);
    }

    @Override
    protected void check(OrganizationEntity org, DocumentType t, DocumentType before, List<FieldError> errors) {
        if (t.name() == null || t.subject() == null) {
            return;
        }
        boolean taken = t.id() == null
                ? types.existsByOrganisationIdAndSubjectAndNameIgnoreCase(org.getId(), t.subject(), t.name())
                : types.existsByOrganisationIdAndSubjectAndNameIgnoreCaseAndIdNot(org.getId(), t.subject(), t.name(), t.id());
        if (taken) {
            errors.add(FieldError.of("name", "documentType.name.taken", t.name()));
        }
    }

    @Override
    protected FieldError uniqueViolation(DocumentType t, String databaseMessage) {
        return databaseMessage.contains("document_type_name_uq")
                ? FieldError.of("name", "documentType.name.taken", t.name()) : null;
    }

    @Override
    protected DocumentTypeEntity newEntity(long organisationId, Instant now) {
        return new DocumentTypeEntity(organisationId, now);
    }

    @Override
    protected DocumentTypeView view(DocumentTypeEntity e, OrganizationEntity org) {
        return new DocumentTypeView(e.getId(), e.getVersion(), e.getName(), e.getSubject(), e.isMandatory(), e.isActive());
    }
}
