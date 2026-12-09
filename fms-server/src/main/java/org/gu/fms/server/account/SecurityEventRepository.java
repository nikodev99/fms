package org.gu.fms.server.account;

import org.springframework.data.jpa.repository.JpaRepository;

/** {@code security_event}: insert and read only. */
public interface SecurityEventRepository extends JpaRepository<SecurityEventEntity, Long> {

    /** The latest 100 events of a user (profile › activity). */
    java.util.List<SecurityEventEntity> findTop100ByUserIdOrderByOccurredAtDesc(Long userId);

    /** The latest 200 events of the members of an organisation (owner). */
    java.util.List<SecurityEventEntity> findTop200ByUserIdInOrderByOccurredAtDesc(java.util.Collection<Long> userIds);
}
