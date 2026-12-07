package org.gu.fms.server.platform.files;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface StoredFileRepository extends JpaRepository<StoredFileEntity, Long> {

    Optional<StoredFileEntity> findByIdAndOrganisationId(Long id, Long organisationId);
}
