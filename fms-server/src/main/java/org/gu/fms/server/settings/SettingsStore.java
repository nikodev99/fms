package org.gu.fms.server.settings;

import org.gu.fms.domain.common.Percent;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.server.org.OrganizationRepository;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.error.StaleDataException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Simple settings of the organisation, key → text, same keys and text format as the desktop {@code SettingsStore}
 * (booleans "true"/"false", percentages in basis points, amounts in minor units, dates ISO).
 * <p>
 * The keys of one settings form are read and written together. Their highest version is the form's version: a save
 * carries the version the client loaded, and the organisation row is locked during the save, so two users saving
 * the same form at once get 409 {@code stale_data} instead of overwriting each other.
 */
@Component
public class SettingsStore {

    static final String AUDIT_TYPE = "setting";

    /** Values of a form's keys; a key never written is absent; {@code version} 0 = nothing written yet. */
    public record Snapshot(Map<String, String> values, long version) {

        public String get(String key) {
            return values.get(key);
        }
    }

    private final OrganisationSettingRepository settings;
    private final OrganizationRepository organisations;
    private final AuditLog audit;
    private final Clock clock;

    public SettingsStore(OrganisationSettingRepository settings, OrganizationRepository organisations, AuditLog audit,
                         Clock clock) {
        this.settings = settings;
        this.organisations = organisations;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true, propagation = Propagation.SUPPORTS)
    public Snapshot read(long organisationId, Collection<String> keys) {
        List<OrganisationSettingEntity> rows = settings.findByIdOrganisationIdAndIdKeyIn(organisationId, keys);
        Map<String, String> values = new LinkedHashMap<>();
        rows.forEach(r -> values.put(r.getKey(), r.getValue()));
        long version = rows.stream().mapToLong(OrganisationSettingEntity::getVersion).max().orElse(0);
        return new Snapshot(values, version);
    }

    /**
     * Writes every value of {@code values} (null = "not set", the row is kept) on version + 1 and traces the
     * differences in the audit journal ({@code setting}). Must run inside the caller's transaction.
     *
     * @param form            name of the form, written as the audit reason (e.g. "fleet")
     * @param expectedVersion version the client loaded; null skips the check (server-side writes)
     * @return the new version
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public long write(long organisationId, String form, Map<String, String> values, Long expectedVersion) {
        organisations.lockById(organisationId);
        Map<String, OrganisationSettingEntity> rows = settings
                .findByIdOrganisationIdAndIdKeyIn(organisationId, values.keySet()).stream()
                .collect(Collectors.toMap(OrganisationSettingEntity::getKey, Function.identity()));
        long current = rows.values().stream().mapToLong(OrganisationSettingEntity::getVersion).max().orElse(0);
        if (expectedVersion != null && expectedVersion != current) {
            throw new StaleDataException(AUDIT_TYPE + ":" + form, organisationId, expectedVersion);
        }
        long next = current + 1;
        Instant now = clock.instant();
        Map<String, Object> before = new LinkedHashMap<>();
        Map<String, Object> after = new LinkedHashMap<>();
        values.forEach((key, value) -> {
            OrganisationSettingEntity row = rows.get(key);
            String previous = row == null ? null : row.getValue();
            if (row == null) {
                row = new OrganisationSettingEntity(organisationId, key);
            }
            row.write(value, next, now);
            settings.save(row);
            if (!Objects.equals(previous, value)) {
                before.put(key, previous);
                after.put(key, value);
            }
        });
        if (!after.isEmpty()) {
            audit.updated(AUDIT_TYPE, organisationId, before, after, form);
        }
        return next;
    }

    // ---------------------------------------------------------------- text format, same as the desktop

    /** Percent → basis points ("8000" = 80 %). */
    public static String text(Percent percent) {
        return percent == null ? null : Long.toString(percent.basisPoints());
    }

    /** Amount → minor units. */
    public static String text(Money money) {
        return money == null ? null : Long.toString(money.minor());
    }

    public static Percent percent(String text, Percent fallback) {
        return text == null ? fallback : Percent.ofBasisPoints(Long.parseLong(text));
    }

    public static Money money(String text, CurrencyUnit currency) {
        return text == null ? null : Money.of(Long.parseLong(text), currency);
    }

    public static long longValue(String text, long fallback) {
        return text == null ? fallback : Long.parseLong(text);
    }

    public static boolean bool(String text, boolean fallback) {
        return text == null ? fallback : Boolean.parseBoolean(text);
    }
}
