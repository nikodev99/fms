package org.gu.fms.server.platform.mail;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import org.gu.fms.server.platform.mail.OutboundEmailEntity.Status;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** {@code outbound_email}. */
public interface OutboundEmailRepository extends JpaRepository<OutboundEmailEntity, UUID> {

    /** Anti-spam of the public forms. */
    boolean existsByRecipientAndKindAndCreatedAtAfter(String recipient, String kind, Instant since);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from OutboundEmailEntity e where e.id = :id")
    Optional<OutboundEmailEntity> lockById(@Param("id") UUID id);

    /** E-mails never attempted, created in the window: their job may never have been created. Oldest first. */
    @Query("""
            select e.id from OutboundEmailEntity e
            where e.status = :status and e.attempts = 0 and e.createdAt > :from and e.createdAt < :to
            order by e.createdAt
            """)
    List<UUID> findIdsNotAttempted(@Param("status") Status status, @Param("from") Instant from,
                                   @Param("to") Instant to, Pageable page);

    /** Still pending long after creation (job lost or deleted from the dashboard): abandoned, body erased. */
    @Modifying
    @Transactional
    @Query("""
            update OutboundEmailEntity e
            set e.status = :failed, e.bodyText = null, e.bodyHtml = null, e.lastError = :reason
            where e.status = :pending and e.createdAt < :before
            """)
    int abandonPendingBefore(@Param("pending") Status pending, @Param("failed") Status failed,
                             @Param("reason") String reason, @Param("before") Instant before);

    @Modifying
    @Transactional
    @Query("delete from OutboundEmailEntity e where e.status in :statuses and e.createdAt < :before")
    int deleteFinishedBefore(@Param("statuses") Collection<Status> statuses, @Param("before") Instant before);
}
