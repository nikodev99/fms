package org.gu.fms.server.settings;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.crud.VersionedRequest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Generic settings form stored as simple keys ({@link SettingsStore}), the SaaS twin of the desktop's
 * {@code *Service} + {@code FormSection} pairs (fleet defaults, collection policy, ITS, recoveries...). One flow:
 * role and writable subscription → form → domain value → shared rules → plan features → write all keys on a new
 * version (409 if someone saved in between) → audit.
 *
 * @param <T> domain value (e.g. {@code FleetPreferences}), read with the desktop's defaults when a key is missing
 * @param <F> form exchanged with the client (carries the version)
 */
@Transactional(readOnly = true)
public abstract class SettingsFormService<T, F extends VersionedRequest> {

    protected final SettingsStore store;
    protected final OrganizationService organisations;
    protected final SettingsAccess access;

    protected SettingsFormService(SettingsStore store, OrganizationService organisations, SettingsAccess access) {
        this.store = store;
        this.organisations = organisations;
        this.access = access;
    }

    /** Short name of the form, used as the audit reason ("fleet", "its"...). */
    protected abstract String name();

    protected abstract SettingsSection section();

    /** Keys of the form (desktop key names). */
    protected abstract List<String> keys();

    /** Value from the stored keys, with the desktop's fallback for a missing key. */
    protected abstract T read(SettingsStore.Snapshot stored, OrganizationEntity org);

    /** Keys to write for a validated value. */
    protected abstract Map<String, String> write(T value);

    /** Form → domain value; may throw a {@link ValidationException} for a value the domain type cannot hold. */
    protected abstract T fromForm(F form, OrganizationEntity org);

    protected abstract F toForm(T value, long version, OrganizationEntity org);

    /** Shared rules (domain), plus checks against the previous value. */
    protected List<FieldError> validate(T value, T before, OrganizationEntity org) {
        return List.of();
    }

    /** Plan features needed by the change. */
    protected void authorize(T value, T before) {
    }

    /** Effects in the same transaction (e.g. the company name copied on the organisation). */
    protected void afterWrite(T value, T before, OrganizationEntity org) {
    }

    // ------------------------------------------------------------------ operations

    public F get() {
        OrganizationEntity org = organisations.current();
        SettingsStore.Snapshot stored = store.read(org.getId(), keys());
        return toForm(read(stored, org), stored.version(), org);
    }

    /** Current value, for the other modules (no access check: reading settings is open to every member). */
    public T current() {
        OrganizationEntity org = organisations.current();
        return read(store.read(org.getId(), keys()), org);
    }

    @Transactional
    public F save(F form) {
        access.requireEdit(section());
        OrganizationEntity org = organisations.current();
        T before = read(store.read(org.getId(), keys()), org);
        T value = fromForm(form, org);
        ValidationException.throwIfAny(validate(value, before, org));
        authorize(value, before);
        long version = store.write(org.getId(), name(), write(value), form.version() == null ? -1L : form.version());
        afterWrite(value, before, org);
        return toForm(value, version, org);
    }
}
