package org.gu.fms.server.account;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** {@code membership}. */
public interface MembershipRepository extends JpaRepository<MembershipEntity, Long> {

    /** Version 1: at most one (unique index membership_user_uq). */
    Optional<MembershipEntity> findByUserId(long userId);

    java.util.List<MembershipEntity> findByOrganisationIdOrderByIdAsc(long organisationId);
}
