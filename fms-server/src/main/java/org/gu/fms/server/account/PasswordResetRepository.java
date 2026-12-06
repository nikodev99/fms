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

/** {@code password_reset}. */
public interface PasswordResetRepository extends JpaRepository<PasswordResetEntity, Long> {

    Optional<PasswordResetEntity> findByTokenHash(String tokenHash);

    /** The link, locked: two submissions of the same link change the password once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from PasswordResetEntity r where r.tokenHash = :tokenHash")
    Optional<PasswordResetEntity> lockByTokenHash(@Param("tokenHash") String tokenHash);

    /** A new link makes the previous ones useless. */
    @Modifying
    @Transactional
    @Query("update PasswordResetEntity r set r.usedAt = :now where r.userId = :userId and r.usedAt is null")
    int closeOpenLinks(@Param("userId") long userId, @Param("now") Instant now);

    @Modifying
    @Transactional
    @Query("delete from PasswordResetEntity r where r.expiresAt < :before")
    int deleteExpiredBefore(@Param("before") Instant before);
}
