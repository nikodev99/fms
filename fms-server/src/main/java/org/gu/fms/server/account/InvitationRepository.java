package org.gu.fms.server.account;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvitationRepository extends JpaRepository<InvitationEntity, Long> {

    Optional<InvitationEntity> findByIdAndOrganisationId(Long id, Long organisationId);

    Optional<InvitationEntity> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from InvitationEntity i where i.tokenHash = :tokenHash")
    Optional<InvitationEntity> lockByTokenHash(@Param("tokenHash") String tokenHash);

    /** Invitations not accepted nor cancelled (expired ones included: they can be sent again). */
    @Query("""
            select i from InvitationEntity i where i.organisationId = :org and i.acceptedAt is null
            and i.cancelledAt is null order by i.createdAt desc""")
    List<InvitationEntity> findPending(@Param("org") long organisationId);

    /** Seats reserved by open invitations (the plan's "users" limit). */
    @Query("""
            select count(i) from InvitationEntity i where i.organisationId = :org and i.acceptedAt is null
            and i.cancelledAt is null and i.expiresAt > :now""")
    long countOpen(@Param("org") long organisationId, @Param("now") Instant now);
}
