package org.gu.fms.server.tenant;

import java.util.Optional;

/**
 * Organisation (tenant) and actor of the current request. Filled by a servlet filter, cleared after the request:
 * today the dev stub ({@link DevTenantFilter}), later the JWT authentication filter. Business code only calls
 * {@link #requireOrganisationId()} and never reads an organization id from the request body or URL.
 */
public final class TenantContext {

    public record Current(long organisationId, String actor) {
    }

    private static final ThreadLocal<Current> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(long organisationId, String actor) {
        CURRENT.set(new Current(organisationId, actor));
    }

    public static void clear() {
        CURRENT.remove();
    }

    public static Optional<Long> organisationId() {
        return Optional.ofNullable(CURRENT.get()).map(Current::organisationId);
    }

    public static long requireOrganisationId() {
        Current c = CURRENT.get();
        if (c == null) {
            throw new NoTenantException();
        }
        return c.organisationId();
    }

    /** Who performs the operation, for the audit journal ({@code dev}, later {@code user:42}). */
    public static String actor() {
        Current c = CURRENT.get();
        return c == null ? "system" : c.actor();
    }
}
