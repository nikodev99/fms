package org.gu.fms.server.doc;

import org.gu.fms.domain.document.DocumentType;
import org.gu.fms.server.platform.crud.TenantRepository;

import java.util.List;

public interface DocumentTypeRepository extends TenantRepository<DocumentTypeEntity> {

    List<DocumentTypeEntity> findByOrganisationIdOrderBySubjectAscNameAsc(Long organisationId);

    boolean existsByOrganisationIdAndSubjectAndNameIgnoreCase(Long organisationId, DocumentType.DocumentSubject subject, String name);

    boolean existsByOrganisationIdAndSubjectAndNameIgnoreCaseAndIdNot(Long organisationId, DocumentType.DocumentSubject subject, String name, Long id);
}
