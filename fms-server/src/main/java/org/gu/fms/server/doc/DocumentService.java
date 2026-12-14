package org.gu.fms.server.doc;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.document.DocumentRules;
import org.gu.fms.domain.document.DocumentType.DocumentSubject;
import org.gu.fms.domain.document.FleetDocument;
import org.gu.fms.server.doc.api.DocumentRequest;
import org.gu.fms.server.doc.api.DocumentView;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.error.NotFoundException;
import org.gu.fms.server.platform.error.StaleDataException;
import org.gu.fms.server.platform.files.StoredFileEntity;
import org.gu.fms.server.platform.files.StoredFiles;
import org.gu.fms.server.settings.ModuleArea;
import org.gu.fms.server.settings.SettingsAccess;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Documents of vehicles and drivers (instructions §8), the SaaS twin of the desktop DocumentService:
 * <ul>
 *   <li>one current document per owner and type; a new one comes by {@link #renew renewal}, which keeps the old one in
 *       the history;</li>
 *   <li>a document typed by mistake can be deleted while it is the current one: the one it replaced becomes current
 *       again;</li>
 *   <li>an already expired document can be recorded (catching up a history): it is reported, not refused;</li>
 *   <li>files (PDF scan, photo): stored in the database, added or removed only on the current document; the history
 *       keeps its own.</li>
 * </ul>
 * Changes: owner and fleet manager ({@link ModuleArea#FLEET}).
 */
@Service
@Transactional(readOnly = true)
public class DocumentService {

    static final String AUDIT_TYPE = "fleet_document";

    private final FleetDocumentRepository documents;
    private final DocumentFileRepository links;
    private final DocumentTypeRepository types;
    private final DocumentOwners owners;
    private final StoredFiles files;
    private final OrganizationService organisations;
    private final SettingsAccess access;
    private final AuditLog audit;
    private final Clock clock;

    public DocumentService(FleetDocumentRepository documents, DocumentFileRepository links,
                           DocumentTypeRepository types, DocumentOwners owners, StoredFiles files,
                           OrganizationService organisations, SettingsAccess access, AuditLog audit, Clock clock) {
        this.documents = documents;
        this.links = links;
        this.types = types;
        this.owners = owners;
        this.files = files;
        this.organisations = organisations;
        this.access = access;
        this.audit = audit;
        this.clock = clock;
    }

    /** History of an owner for a type, current document first. */
    public List<DocumentView> history(DocumentSubject subject, long ownerId, long typeId) {
        OrganizationEntity org = organisations.current();
        Context ctx = context(org);
        return documents.history(org.getId(), typeId, subject, ownerId).stream().map(ctx::view).toList();
    }

    @Transactional
    public DocumentView create(DocumentRequest request) {
        access.requireEdit(ModuleArea.FLEET);
        return create(organisations.current(), request, null);
    }

    private DocumentView create(OrganizationEntity org, DocumentRequest request, Long transactionId) {
        FleetDocument d = DocumentRules.normalize(toDomain(request, null, 0));
        List<FieldError> errors = new ArrayList<>(DocumentRules.validate(d, organisations.today(org)));
        DocumentTypeEntity type = check(org, d, errors);
        if (type != null && d.ownerId() != null) {
            if (!type.isActive()) {
                errors.add(FieldError.of("typeId", "document.typeInactive"));
            }
            if (documents.findCurrent(org.getId(), d.typeId(), d.subject(), d.ownerId()).isPresent()) {
                errors.add(FieldError.of(null, "document.currentExists", type.getName()));
            }
        }
        ValidationException.throwIfAny(errors);

        FleetDocumentEntity entity = insert(new FleetDocumentEntity(org.getId(), d, clock.instant()).paidBy(transactionId),
                type);
        DocumentView view = context(org).view(entity);
        audit.created(AUDIT_TYPE, entity.getId(), view);
        return view;
    }

    /** Details of a document (number, issuer, dates, notes): type and owner do not change. */
    @Transactional
    public DocumentView update(long id, DocumentRequest request) {
        access.requireEdit(ModuleArea.FLEET);
        OrganizationEntity org = organisations.current();
        FleetDocumentEntity entity = load(id, org.getId(), request.version());
        Context ctx = context(org);
        DocumentView before = ctx.view(entity);
        FleetDocument stored = entity.toDomain(org.currencyUnit());
        FleetDocument d = DocumentRules.normalize(toDomain(request, id, entity.getVersion()));
        List<FieldError> errors = new ArrayList<>(DocumentRules.validate(d, organisations.today(org)));
        if (!stored.typeId().equals(d.typeId()) || stored.subject() != d.subject()
                || !stored.ownerId().equals(d.ownerId())) {
            errors.add(FieldError.of(null, "document.ownerFixed"));
        }
        ValidationException.throwIfAny(errors);

        entity.apply(d, clock.instant());
        entity = documents.saveAndFlush(entity);
        DocumentView after = context(org).view(entity);
        audit.updated(AUDIT_TYPE, id, before, after, null);
        return after;
    }

    /** Renews the current document {@code previousId}: the new one becomes the current document. */
    @Transactional
    public DocumentView renew(long previousId, DocumentRequest request) {
        access.requireEdit(ModuleArea.FLEET);
        return renew(organisations.current(), previousId, request, null);
    }

    private DocumentView renew(OrganizationEntity org, long previousId, DocumentRequest request, Long transactionId) {
        FleetDocumentEntity previous = load(previousId, org.getId(), request.version());
        FleetDocument stored = previous.toDomain(org.currencyUnit());
        FleetDocument next = DocumentRules.normalize(toDomain(request, null, 0));
        List<FieldError> errors = new ArrayList<>(DocumentRules.validate(next, organisations.today(org)));
        errors.addAll(DocumentRules.validateRenewal(stored, next));
        ValidationException.throwIfAny(errors);

        Instant now = clock.instant();
        previous.supersede(true, now);
        documents.saveAndFlush(previous);
        DocumentTypeEntity type = types.findByIdAndOrganisationId(stored.typeId(), org.getId()).orElse(null);
        FleetDocumentEntity entity = insert(new FleetDocumentEntity(org.getId(), next.replacing(previousId), now)
                .paidBy(transactionId), type);
        DocumentView view = context(org).view(entity);
        audit.created(AUDIT_TYPE, entity.getId(), view);
        audit.updated(AUDIT_TYPE, previousId, Map.of("superseded", false), Map.of("superseded", true,
                "supersededBy", entity.getId()), "renewed");
        return view;
    }

    /**
     * An outflow paid this document (ADR SaaS-014): the current document of this type and owner is renewed with the
     * new dates (issuer and notes kept), or the first one is created when none is recorded yet. The new document
     * records the transaction. Called by the treasury in the transaction that posts the outflow: the member's right to
     * record an outflow is checked there, not the right to edit the fleet. Field errors are prefixed "document."
     */
    @Transactional
    public DocumentView paid(OrganizationEntity org, DocumentSubject subject, long ownerId, long typeId, String number,
                             LocalDate issuedOn, LocalDate expiresOn, long transactionId) {
        try {
            Optional<FleetDocumentEntity> current = documents.findCurrent(org.getId(), typeId, subject, ownerId);
            if (current.isPresent()) {
                FleetDocument stored = current.get().toDomain(org.currencyUnit());
                DocumentRequest request = new DocumentRequest(current.get().getVersion(), typeId, subject, ownerId,
                        number == null || number.isBlank() ? stored.number() : number, stored.issuer(), issuedOn,
                        expiresOn, null);
                return renew(org, current.get().getId(), request, transactionId);
            }
            return create(org, new DocumentRequest(null, typeId, subject, ownerId, number, null, issuedOn, expiresOn,
                    null), transactionId);
        } catch (ValidationException e) {
            List<FieldError> errors = new ArrayList<>();
            for (FieldError fe : e.errors()) {
                errors.add(new FieldError(fe.field() == null ? "document" : "document." + fe.field(), fe.messageKey(),
                        fe.args()));
            }
            throw new ValidationException(errors);
        }
    }

    /** Deletes a document typed by mistake: only the current one; its files go with it, its predecessor is restored. */
    @Transactional
    public void delete(long id, Long version) {
        access.requireEdit(ModuleArea.FLEET);
        OrganizationEntity org = organisations.current();
        FleetDocumentEntity entity = load(id, org.getId(), version);
        if (entity.isSuperseded()) {
            throw ValidationException.of(FieldError.of(null, "document.deleteHistory"));
        }
        DocumentView before = context(org).view(entity);
        for (DocumentFileEntity link : links.findByOrganisationIdAndDocumentIdOrderByIdAsc(org.getId(), id)) {
            StoredFileEntity file = files.read(org.getId(), link.getFileId());
            links.delete(link);
            links.flush();
            files.delete(file);
        }
        Long replaced = entity.getReplacesId();
        documents.delete(entity);
        documents.flush();
        if (replaced != null) {
            documents.findByIdAndOrganisationId(replaced, org.getId()).ifPresent(p -> {
                p.supersede(false, clock.instant());
                documents.saveAndFlush(p);
            });
        }
        audit.deleted(AUDIT_TYPE, id, before);
    }

    /** Adds a file (scan, photo) to the current document {@code documentId}. */
    @Transactional
    public DocumentView attach(long documentId, String fileName, byte[] content) {
        access.requireEdit(ModuleArea.FLEET);
        OrganizationEntity org = organisations.current();
        FleetDocumentEntity doc = documents.findByIdAndOrganisationId(documentId, org.getId())
                .orElseThrow(() -> new NotFoundException(AUDIT_TYPE, documentId));
        if (doc.isSuperseded()) {
            throw ValidationException.of(FieldError.of(null, "document.attachment.history"));
        }
        StoredFileEntity file = files.put(org.getId(), fileName, content);
        links.saveAndFlush(new DocumentFileEntity(org.getId(), documentId, file.getId(), clock.instant()));
        audit.updated(AUDIT_TYPE, documentId, null, Map.of("attached", file.getName(), "fileId", file.getId(),
                "sha256", file.getSha256()), "file");
        return context(org).view(doc);
    }

    /** Removes a file added by mistake (current document only): the stored file is deleted. */
    @Transactional
    public DocumentView detach(long fileId) {
        access.requireEdit(ModuleArea.FLEET);
        OrganizationEntity org = organisations.current();
        DocumentFileEntity link = links.findByOrganisationIdAndFileId(org.getId(), fileId)
                .orElseThrow(() -> new NotFoundException("document_file", fileId));
        FleetDocumentEntity doc = documents.findByIdAndOrganisationId(link.getDocumentId(), org.getId()).orElseThrow();
        if (doc.isSuperseded()) {
            throw ValidationException.of(FieldError.of(null, "document.attachment.history"));
        }
        StoredFileEntity file = files.read(org.getId(), fileId);
        links.delete(link);
        links.flush();
        files.delete(file);
        audit.updated(AUDIT_TYPE, doc.getId(), Map.of("detached", file.getName(), "fileId", fileId), null, "file");
        return context(org).view(doc);
    }

    /** Content of a document's file (any member can read it; never through a public URL). */
    public StoredFileEntity content(long fileId) {
        OrganizationEntity org = organisations.current();
        links.findByOrganisationIdAndFileId(org.getId(), fileId)
                .orElseThrow(() -> new NotFoundException("document_file", fileId));
        return files.read(org.getId(), fileId);
    }

    // ------------------------------------------------------------------ for the compliance view

    /** Views of the current documents of the organisation, by "SUBJECT:ownerId:typeId". */
    Map<String, DocumentView> currentViews(OrganizationEntity org) {
        Context ctx = context(org);
        return documents.findByOrganisationIdAndSupersededFalse(org.getId()).stream()
                .collect(Collectors.toMap(d -> d.getSubject() + ":" + d.ownerId() + ":" + d.getTypeId(), ctx::view,
                        (a, _) -> a));
    }

    // ------------------------------------------------------------------ internals

    private DocumentTypeEntity check(OrganizationEntity org, FleetDocument d, List<FieldError> errors) {
        if (d.typeId() == null || d.subject() == null || d.ownerId() == null) {
            return null;
        }
        Optional<DocumentTypeEntity> type = types.findByIdAndOrganisationId(d.typeId(), org.getId());
        if (type.isEmpty() || type.get().getSubject() != d.subject()) {
            errors.add(FieldError.of("typeId", "document.typeMismatch"));
            return null;
        }
        if (!owners.exists(org.getId(), d.subject(), d.ownerId())) {
            errors.add(FieldError.of("ownerId", "document.ownerUnknown"));
        }
        return type.get();
    }

    private FleetDocumentEntity insert(FleetDocumentEntity entity, DocumentTypeEntity type) {
        try {
            return documents.saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            if (String.valueOf(e.getMostSpecificCause().getMessage()).contains("fleet_document_current")) {
                throw ValidationException.of(FieldError.of(null, "document.currentExists",
                        type == null ? "" : type.getName()));
            }
            throw e;
        }
    }

    private FleetDocumentEntity load(long id, long organisationId, Long version) {
        FleetDocumentEntity entity = documents.findByIdAndOrganisationId(id, organisationId)
                .orElseThrow(() -> new NotFoundException(AUDIT_TYPE, id));
        if (version == null || version != entity.getVersion()) {
            throw new StaleDataException(AUDIT_TYPE, id, version == null ? -1 : version);
        }
        return entity;
    }

    static FleetDocument toDomain(DocumentRequest r, Long id, long version) {
        DocumentSubject subject = r.subject();
        Long vehicleId = subject == DocumentSubject.VEHICLE ? r.ownerId() : null;
        Long driverId = subject == DocumentSubject.DRIVER ? r.ownerId() : null;
        return new FleetDocument(id, version, r.typeId(), subject, vehicleId, driverId, r.number(), r.issuer(),
                r.issuedOn(), r.expiresOn(), null, false, r.notes());
    }

    private Context context(OrganizationEntity org) {
        Map<Long, String> typeNames = types.findByOrganisationIdOrderBySubjectAscNameAsc(org.getId()).stream()
                .collect(Collectors.toMap(DocumentTypeEntity::getId, DocumentTypeEntity::getName, (a, _) -> a));
        Map<Long, List<DocumentView.FileView>> filesByDocument = links.infos(org.getId()).stream()
                .collect(Collectors.groupingBy(DocumentFileInfo::documentId, Collectors.mapping(
                        f -> new DocumentView.FileView(f.fileId(), f.name(), f.contentType(), f.sizeBytes(), f.addedAt()),
                        Collectors.toList())));
        return new Context(typeNames, owners.labels(org.getId()), filesByDocument);
    }

    private record Context(Map<Long, String> typeNames, DocumentOwners.Labels labels,
                           Map<Long, List<DocumentView.FileView>> files) {
        DocumentView view(FleetDocumentEntity e) {
            FleetDocument d = e.toDomain(null);
            return new DocumentView(e.getId(), e.getVersion(), d.typeId(), typeNames.getOrDefault(d.typeId(), "?"),
                    d.subject(), d.ownerId(), labels.of(d.subject(), d.ownerId()), d.number(), d.issuer(), d.issuedOn(),
                    d.expiresOn(), d.replacesId(), !d.superseded(), d.notes(), files.getOrDefault(e.getId(), List.of()),
                    e.getCreatedAt(), e.getTransactionId());
        }
    }
}
