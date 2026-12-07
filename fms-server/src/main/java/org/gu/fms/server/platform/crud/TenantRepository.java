package org.gu.fms.server.platform.crud;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

import java.util.Optional;

/** Repository of a {@link TenantEntity}: every read by id is scoped by organisation (another tenant's id is 404). */
@NoRepositoryBean
public interface TenantRepository<E> extends JpaRepository<E, Long> {

    Optional<E> findByIdAndOrganisationId(Long id, Long organisationId);
}
