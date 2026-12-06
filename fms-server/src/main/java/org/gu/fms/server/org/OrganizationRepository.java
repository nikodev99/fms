package org.gu.fms.server.org;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface OrganizationRepository extends JpaRepository<OrganizationEntity, Long> {

    Optional<OrganizationEntity> findFirstByNameOrderByIdAsc(String name);

    /**
     * The organisation row locked until the end of the transaction: serialises operations that must not run twice
     * at once for one organisation (subscription choice after a double click, two tabs of the owner).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OrganizationEntity o where o.id = :id")
    Optional<OrganizationEntity> lockById(@Param("id") long id);
}
