package org.gu.fms.server.doc;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DocumentFileRepository extends JpaRepository<DocumentFileEntity, Long> {

    List<DocumentFileEntity> findByOrganisationIdAndDocumentIdOrderByIdAsc(Long organisationId, Long documentId);

    Optional<DocumentFileEntity> findByOrganisationIdAndFileId(Long organisationId, Long fileId);

    /** Name, type and size of the files of these documents, without loading their content. */
    @Query("select new org.gu.fms.server.doc.DocumentFileInfo("
            + "l.documentId, f.id, f.name, f.contentType, f.sizeBytes, l.createdAt)"
            + " from DocumentFileEntity l, StoredFileEntity f"
            + " where l.organisationId = :org and f.id = l.fileId and f.organisationId = :org"
            + " order by l.id")
    List<DocumentFileInfo> infos(@Param("org") long organisationId);
}
