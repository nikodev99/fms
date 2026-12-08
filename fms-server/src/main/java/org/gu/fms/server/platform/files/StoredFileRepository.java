package org.gu.fms.server.platform.files;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface StoredFileRepository extends JpaRepository<StoredFileEntity, Long> {

    Optional<StoredFileEntity> findByIdAndOrganisationId(Long id, Long organisationId);

    /** Bytes stored by an organisation (logo and attachments): the "storage_mb" usage of the plan. */
    @Query("select coalesce(sum(f.sizeBytes), 0) from StoredFileEntity f where f.organisationId = :org")
    long totalBytes(@Param("org") long organisationId);
}
