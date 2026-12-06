package org.gu.fms.server.account;

import org.springframework.data.jpa.repository.JpaRepository;

/** {@code security_event}: insert and read only. */
public interface SecurityEventRepository extends JpaRepository<SecurityEventEntity, Long> {
}
