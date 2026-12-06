package org.gu.fms.server.platform.error;

/** Unknown id, or an id that belongs to another organisation (both answer 404, never 403, to avoid leaking ids). */
public class NotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public NotFoundException(String entity, Object id) {
        super(entity + " " + id + " not found");
    }
}
