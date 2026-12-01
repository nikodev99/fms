package org.gu.fms.server.platform.audit;

import org.gu.fms.server.tenant.TenantContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes the immutable audit journal (table audit_log, protected by a trigger). Must be called inside the
 * transaction of the change, so the change and its trace are committed or rolled back together.
 */
@Component
public class AuditLog {

    private static final String INSERT = """
            insert into audit_log (organisation_id, entity_type, entity_id, action, actor, reason, before_data, after_data)
            values (:organisationId, :entityType, :entityId, :action, :actor, :reason,
                    cast(:before as jsonb), cast(:after as jsonb))
            """;

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public AuditLog(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void created(String entityType, long entityId, Object after) {
        write(entityType, entityId, "CREATE", null, null, after);
    }

    public void updated(String entityType, long entityId, Object before, Object after, String reason) {
        write(entityType, entityId, "UPDATE", reason, before, after);
    }

    private void write(String entityType, long entityId, String action, String reason, Object before, Object after) {
        jdbc.sql(INSERT)
                .param("organisationId", TenantContext.requireOrganisationId())
                .param("entityType", entityType)
                .param("entityId", entityId)
                .param("action", action)
                .param("actor", TenantContext.actor())
                .param("reason", reason)
                .param("before", before == null ? null : json.writeValueAsString(before))
                .param("after", after == null ? null : json.writeValueAsString(after))
                .update();
    }
}
