package org.gu.fms.server.account;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** {@code refresh_token}. The bulk revocations only touch live tokens ({@code revokedAt is null}). */
public interface RefreshTokenRepository extends JpaRepository<RefreshTokenEntity, Long> {

    /** The presented token, locked: two simultaneous refreshes of one token are handled one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from RefreshTokenEntity t where t.tokenHash = :tokenHash")
    Optional<RefreshTokenEntity> lockByTokenHash(@Param("tokenHash") String tokenHash);

    @Modifying
    @Transactional
    @Query("""
            update RefreshTokenEntity t set t.revokedAt = :now, t.revokeReason = :reason
            where t.familyId = :familyId and t.revokedAt is null
            """)
    int revokeFamily(@Param("familyId") UUID familyId, @Param("reason") RefreshTokenEntity.RevokeReason reason, @Param("now") Instant now);

    @Modifying
    @Transactional
    @Query("""
            update RefreshTokenEntity t set t.revokedAt = :now, t.revokeReason = :reason
            where t.userId = :userId and t.revokedAt is null
            """)
    int revokeAllOfUser(@Param("userId") long userId, @Param("reason") RefreshTokenEntity.RevokeReason reason, @Param("now") Instant now);

    @Modifying
    @Transactional
    @Query("""
            update RefreshTokenEntity t set t.revokedAt = :now, t.revokeReason = :reason
            where t.userId = :userId and t.revokedAt is null and t.familyId <> :keepFamily
            """)
    int revokeOthersOfUser(@Param("userId") long userId, @Param("keepFamily") UUID keepFamily,
                           @Param("reason") RefreshTokenEntity.RevokeReason reason, @Param("now") Instant now);

    @Modifying
    @Transactional
    @Query("delete from RefreshTokenEntity t where t.familyExpiresAt < :before or t.revokedAt < :before")
    int deleteDeadBefore(@Param("before") Instant before);
}
