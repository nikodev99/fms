package org.gu.fms.server.tenant;

/** The request has no organisation: not authenticated (or, in dev, no demo organisation). Mapped to 401. */
public class NoTenantException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public NoTenantException() {
        super("No organisation in the current context");
    }
}
