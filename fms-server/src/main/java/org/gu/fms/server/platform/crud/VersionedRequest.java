package org.gu.fms.server.platform.crud;

/** Body of a create or update: the update carries the version the client loaded (optimistic lock, 409 otherwise). */
public interface VersionedRequest {

    Long version();
}
