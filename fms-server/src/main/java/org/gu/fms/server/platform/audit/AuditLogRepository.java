package org.gu.fms.server.platform.audit;

import org.springframework.data.jpa.repository.JpaRepository;

/** {@code audit_log}: insert and read only. */
public interface AuditLogRepository extends JpaRepository<AuditLogEntity, Long> {
}
