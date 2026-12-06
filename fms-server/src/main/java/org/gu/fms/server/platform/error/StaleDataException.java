package org.gu.fms.server.platform.error;

/** Optimistic lock: the record changed since the client loaded it. The client must reload before saving again. */
public class StaleDataException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public StaleDataException(String entity, Object id, long expectedVersion) {
        super(entity + " " + id + " was modified by someone else (expected version " + expectedVersion + ")");
    }
}
