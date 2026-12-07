package org.gu.fms.server.platform.crud;

import org.gu.fms.domain.money.CurrencyUnit;

import java.time.Instant;

/**
 * JPA entity of one organisation that only stores a domain record: {@link #toDomain} gives the record to the shared
 * rules, {@link #apply} copies a validated record back (identity, version and organisation are never copied).
 *
 * @param <D> domain record (same record as the desktop)
 */
public interface TenantEntity<D> {

    Long getId();

    long getVersion();

    Long getOrganisationId();

    D toDomain(CurrencyUnit currency);

    void apply(D value, Instant now);
}
