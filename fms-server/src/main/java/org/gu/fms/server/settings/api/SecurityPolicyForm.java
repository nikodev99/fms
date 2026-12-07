package org.gu.fms.server.settings.api;

import org.gu.fms.server.platform.crud.VersionedRequest;

/**
 * GET/PUT /api/settings/security. A PUT reads version and idleTimeoutMinutes; the limits are information.
 *
 * @param idleTimeoutMinutes sign-out after this many minutes without activity (every member)
 */
public record SecurityPolicyForm(Long version, Integer idleTimeoutMinutes, int minMinutes, int maxMinutes)
        implements VersionedRequest {
}
