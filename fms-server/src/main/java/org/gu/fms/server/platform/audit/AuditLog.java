package org.gu.fms.server.platform.audit;

import org.gu.fms.server.tenant.TenantContext;
import org.gu.fms.server.platform.audit.AuditLogEntity.Action;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;

/**
 * Writes the immutable audit journal ({@link AuditLogEntity}, protected by a trigger). Must be called inside the
 * transaction of the change, so the change and its trace are committed or rolled back together.
 */
@Component
public class AuditLog {

    private final AuditLogRepository repository;
    private final JsonMapper json;
    private final Clock clock;

    public AuditLog(AuditLogRepository repository, JsonMapper json, Clock clock) {
        this.repository = repository;
        this.json = json;
        this.clock = clock;
    }

    public void created(String entityType, long entityId, Object after) {
        write(entityType, entityId, Action.CREATE, null, null, after);
    }

    public void updated(String entityType, long entityId, Object before, Object after, String reason) {
        write(entityType, entityId, Action.UPDATE, reason, before, after);
    }

    /** Deletion of an unused reference item (category, document type...): the journal keeps its last state. */
    public void deleted(String entityType, long entityId, Object before) {
        write(entityType, entityId, Action.DELETE, null, before, null);
    }

    private void write(String entityType, long entityId, Action action, String reason, Object before, Object after) {
        repository.save(new AuditLogEntity(TenantContext.requireOrganisationId(), entityType, entityId, action,
                TenantContext.actor(), reason, toJson(before), toJson(after), clock.instant()));
    }

    private String toJson(Object value) {
        return value == null ? null : json.writeValueAsString(value);
    }
}