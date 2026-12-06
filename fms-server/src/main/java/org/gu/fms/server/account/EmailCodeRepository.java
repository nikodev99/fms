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

/** {@code email_code}. */
public interface EmailCodeRepository extends JpaRepository<EmailCodeEntity, UUID> {

    /** The code of this challenge, locked: simultaneous submissions are checked one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from EmailCodeEntity c where c.id = :id and c.purpose = :purpose")
    Optional<EmailCodeEntity> lockByIdAndPurpose(@Param("id") UUID id, @Param("purpose") EmailCodes.Purpose purpose);

    /** Closes the codes still open for this user and purpose (a new code replaces them). */
    @Modifying
    @Transactional
    @Query("""
            update EmailCodeEntity c set c.consumedAt = :now
            where c.userId = :userId and c.purpose = :purpose and c.consumedAt is null
            """)
    int closeOpenCodes(@Param("userId") long userId, @Param("purpose") EmailCodes.Purpose purpose,
                       @Param("now") Instant now);

    @Modifying
    @Transactional
    @Query("delete from EmailCodeEntity c where c.expiresAt < :before")
    int deleteExpiredBefore(@Param("before") Instant before);
}
