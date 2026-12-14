package org.gu.fms.server.platform.crud;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.platform.error.NotFoundException;
import org.gu.fms.server.platform.error.StaleDataException;
import org.gu.fms.server.settings.SettingsSection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Generic "create / update / delete" of a reference list of the organisation (categories, document types,
 * contributions...), the SaaS twin of the desktop's {@code AuditedCrudService}. One transaction, always in this order:
 * <ol>
 *   <li>who may do it: role of the section, writable subscription ({@link CrudContext#access()});</li>
 *   <li>request → domain record → shared rules ({@link #normalize}, {@link #validate}: same code as the desktop);</li>
 *   <li>checks that need the database ({@link #check}: unique names, totals...);</li>
 *   <li>plan features ({@link #authorize}), after validation so the user first sees what is wrong with the input;</li>
 *   <li>write, then the audit trace in the same transaction.</li>
 * </ol>
 * A system item ({@link #isSystem}) is locked; deletion is offered only by subclasses that call {@link #delete}
 * from their controller, and the database refuses to delete an item that is used (foreign keys).
 *
 * @param <D> domain record
 * @param <E> JPA entity
 * @param <R> request body
 * @param <V> view returned to the client (also written to the audit journal)
 */
@Transactional(readOnly = true)
public abstract class ReferenceService<D, E extends TenantEntity<D>, R extends VersionedRequest, V> {

    protected final CrudContext ctx;

    protected ReferenceService(CrudContext ctx) {
        this.ctx = ctx;
    }

    /** Entity type in the audit journal, same names as the desktop ("document_type"...). */
    protected abstract String auditType();

    protected abstract SettingsSection section();

    protected abstract TenantRepository<E> repository();

    /** Items of the organisation, in display order. */
    protected abstract List<E> findAll(long organisationId);

    protected abstract D toDomain(R request, Long id, long version, CurrencyUnit currency);

    protected abstract D normalize(D value);

    protected abstract List<FieldError> validate(D value, OrganizationEntity org);

    protected abstract E newEntity(long organisationId, Instant now);

    protected abstract V view(E entity, OrganizationEntity org);

    /**
     * Checks that need the database, inside the transaction.
     *
     * @param before stored state before the change; null for a creation
     */
    protected void check(OrganizationEntity org, D value, D before, List<FieldError> errors) {
    }

    /**
     * Fields of the request kept on the entity only (not in the domain value shared with the desktop); checked and
     * set here, after {@link #authorize}. Nothing by default.
     */
    protected void applyExtra(E entity, R request, OrganizationEntity org) {
    }

    /** Plan features needed by this change (e.g. an advanced provision basis). Throws {@code feature_not_entitled}. */
    protected void authorize(D value, D before) {
    }

    /** System item: neither changed nor deleted. */
    protected boolean isSystem(D value) {
        return false;
    }

    /**
     * Field error for a unique constraint the database refused (two users saving the same name at once);
     * null = not a known constraint, the error goes up as a technical error.
     */
    protected FieldError uniqueViolation(D value, String databaseMessage) {
        return null;
    }

    // ------------------------------------------------------------------ operations

    public List<V> list() {
        OrganizationEntity org = ctx.organisations().current();
        return findAll(org.getId()).stream().map(e -> view(e, org)).toList();
    }

    public V get(long id) {
        OrganizationEntity org = ctx.organisations().current();
        return view(load(id, org.getId()), org);
    }

    @Transactional
    public V create(R request) {
        ctx.access().requireEdit(section());
        OrganizationEntity org = ctx.organisations().current();
        D value = normalize(toDomain(request, null, 0, org.currencyUnit()));
        List<FieldError> errors = new ArrayList<>(validate(value, org));
        check(org, value, null, errors);
        ValidationException.throwIfAny(errors);
        authorize(value, null);

        Instant now = ctx.clock().instant();
        E entity = newEntity(org.getId(), now);
        entity.apply(value, now);
        applyExtra(entity, request, org);
        entity = saveAndFlush(entity, value);

        V view = view(entity, org);
        ctx.audit().created(auditType(), entity.getId(), view);
        return view;
    }

    @Transactional
    public V update(long id, R request) {
        ctx.access().requireEdit(section());
        OrganizationEntity org = ctx.organisations().current();
        E entity = load(id, org.getId());
        requireVersion(entity, request.version());
        D before = entity.toDomain(org.currencyUnit());
        if (isSystem(before)) {
            throw ValidationException.of(FieldError.of(null, "reference.systemLocked"));
        }
        V beforeView = view(entity, org);

        D value = normalize(toDomain(request, id, entity.getVersion(), org.currencyUnit()));
        List<FieldError> errors = new ArrayList<>(validate(value, org));
        check(org, value, before, errors);
        ValidationException.throwIfAny(errors);
        authorize(value, before);

        entity.apply(value, ctx.clock().instant());
        applyExtra(entity, request, org);
        entity = saveAndFlush(entity, value);

        V after = view(entity, org);
        ctx.audit().updated(auditType(), id, beforeView, after, null);
        return after;
    }

    /**
     * Deletes an item nobody uses. A used item is refused by the foreign keys of the modules that use it: the user is
     * asked to deactivate it instead (same message as the desktop).
     */
    @Transactional
    public void delete(long id, Long version) {
        ctx.access().requireEdit(section());
        OrganizationEntity org = ctx.organisations().current();
        E entity = load(id, org.getId());
        requireVersion(entity, version);
        if (isSystem(entity.toDomain(org.currencyUnit()))) {
            throw ValidationException.of(FieldError.of(null, "reference.systemLocked"));
        }
        V before = view(entity, org);
        try {
            repository().delete(entity);
            repository().flush();
        } catch (DataIntegrityViolationException e) {
            String cause = String.valueOf(e.getMostSpecificCause().getMessage());
            if (cause.contains("foreign key")) {
                throw ValidationException.of(FieldError.of(null, "reference.inUse"));
            }
            throw e;
        }
        ctx.audit().deleted(auditType(), id, before);
    }

    // ------------------------------------------------------------------ helpers for subclasses

    protected E load(long id, long organisationId) {
        return repository().findByIdAndOrganisationId(id, organisationId)
                .orElseThrow(() -> new NotFoundException(auditType(), id));
    }

    private void requireVersion(E entity, Long version) {
        if (version == null || version != entity.getVersion()) {
            throw new StaleDataException(auditType(), entity.getId(), version == null ? -1 : version);
        }
    }

    private E saveAndFlush(E entity, D value) {
        try {
            return repository().saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            FieldError mapped = uniqueViolation(value, String.valueOf(e.getMostSpecificCause().getMessage()));
            if (mapped != null) {
                throw ValidationException.of(mapped);
            }
            throw e;
        }
    }
}
