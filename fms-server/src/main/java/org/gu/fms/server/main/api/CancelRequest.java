package org.gu.fms.server.main.api;

import org.gu.fms.server.platform.crud.VersionedRequest;

/** Body of POST /api/maintenance/events/{id}/cancel: the reason is required; the intervention is then frozen. */
public record CancelRequest(Long version, String reason) implements VersionedRequest {
}
