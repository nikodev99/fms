package org.gu.fms.server.tenant;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Organisation (tenant) and actor of the current request. Filled from the access token by
 * {@code TenantContextFilter}, cleared after the request. Business code only calls {@link #requireOrganisationId()}
 * and never reads an organisation id from the request body or URL.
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

    /**
     * Runs {@code work} for an organisation that has no request context yet (sign-up verification, jobs), then
     * restores whatever context was there before.
     */
    public static <T> T callAs(long organisationId, String actor, Supplier<T> work) {
        Current previous = CURRENT.get();
        CURRENT.set(new Current(organisationId, actor));
        try {
            return work.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    /** Who performs the operation, for the audit journal ({@code user:42}, {@code system}). */
    public static String actor() {
        Current c = CURRENT.get();
        return c == null ? "system" : c.actor();
    }
}
