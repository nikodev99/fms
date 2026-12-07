package org.gu.fms.server.platform.crud;

import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.settings.SettingsAccess;
import org.springframework.stereotype.Component;

import java.time.Clock;

/** What every {@link ReferenceService} needs, in one bean, so a new reference service has a one-line constructor. */
@Component
public record CrudContext(OrganizationService organisations, SettingsAccess access, AuditLog audit, Clock clock) {
}
