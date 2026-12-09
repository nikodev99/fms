package org.gu.fms.server.account;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/** {@code app_user}. Addresses are passed already normalised (lower case). */
public interface UserAccountRepository extends JpaRepository<UserAccountEntity, Long> {

    Optional<UserAccountEntity> findByEmail(String email);

    boolean existsByEmail(String email);

    /** The row, locked until the end of the transaction. The only way to load a user that is going to change. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UserAccountEntity u where u.id = :id")
    Optional<UserAccountEntity> lockById(@Param("id") long id);

    /** Members of an organisation whose account is active (the plan's "users" limit). */
    @Query("""
            select count(u) from UserAccountEntity u, MembershipEntity m where m.userId = u.id
            and m.organisationId = :org and u.status = org.gu.fms.server.account.UserAccountEntity.Status.ACTIVE""")
    long countActiveMembers(@Param("org") long organisationId);

}
