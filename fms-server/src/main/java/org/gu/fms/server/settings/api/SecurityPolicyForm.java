package org.gu.fms.server.settings.api;

import org.gu.fms.server.platform.crud.VersionedRequest;

/**
 * GET/PUT /api/settings/security. A PUT reads version and idleTimeoutMinutes; the limits are information
 * (boxed: a PUT leaves them out, and Jackson 3 refuses a missing primitive).
 *
 * @param idleTimeoutMinutes sign-out after this many minutes without activity (every member)
 */
public record SecurityPolicyForm(Long version, Integer idleTimeoutMinutes, Integer minMinutes, Integer maxMinutes)
        implements VersionedRequest {
}
