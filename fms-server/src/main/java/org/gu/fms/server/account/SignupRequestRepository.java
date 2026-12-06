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

/** {@code signup_request}. */
public interface SignupRequestRepository extends JpaRepository<SignupRequestEntity, Long> {

    /**
     * Creates the request, or replaces the one already waiting for this address, unless its e-mail was sent after
     * {@code cutoff} (anti-spam). Native on purpose: {@code INSERT ... ON CONFLICT} is the only way to do this in one
     * atomic statement; a read-then-insert would let two simultaneous sign-ups of a new address collide on the
     * unique index.
     *
     * @return 1 if stored (send the e-mail), 0 if an e-mail was sent too recently
     */
    @Modifying
    @Transactional
    @Query(nativeQuery = true, value = """
            insert into signup_request (email, organisation_name, full_name, phone, password_hash, token_hash,
                                        expires_at, last_sent_at, created_at)
            values (:email, :organisationName, :fullName, :phone, :passwordHash, :tokenHash, :expiresAt, :now, :now)
            on conflict (email) do update
                set organisation_name = excluded.organisation_name, full_name = excluded.full_name,
                    phone = excluded.phone, password_hash = excluded.password_hash,
                    token_hash = excluded.token_hash, expires_at = excluded.expires_at,
                    last_sent_at = excluded.last_sent_at, created_at = excluded.created_at
                where signup_request.last_sent_at <= :cutoff
            """)
    int upsert(@Param("email") String email, @Param("organisationName") String organisationName,
               @Param("fullName") String fullName, @Param("phone") String phone,
               @Param("passwordHash") String passwordHash, @Param("tokenHash") String tokenHash,
               @Param("expiresAt") Instant expiresAt, @Param("now") Instant now, @Param("cutoff") Instant cutoff);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from SignupRequestEntity s where s.email = :email")
    Optional<SignupRequestEntity> lockByEmail(@Param("email") String email);

    /** The request of this link, locked until the end of the transaction (two clicks: one account). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from SignupRequestEntity s where s.tokenHash = :tokenHash")
    Optional<SignupRequestEntity> lockByTokenHash(@Param("tokenHash") String tokenHash);

    Optional<SignupRequestEntity> findByEmailAndExpiresAtAfter(String email, Instant now);

    @Modifying
    @Transactional
    @Query("delete from SignupRequestEntity s where s.expiresAt < :before")
    int deleteExpiredBefore(@Param("before") Instant before);
}
