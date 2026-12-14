package org.gu.fms.server.doc;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.gu.fms.domain.document.DocumentType.DocumentSubject;
import org.gu.fms.domain.document.FleetDocument;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.platform.crud.TenantEntity;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Persistence of a {@link FleetDocument}. Type and owner are written once (the database refuses a change); the
 * replacement chain ({@code replacesId}, {@code superseded}) is managed by the service, never by the form.
 */
@Entity
@Table(name = "fleet_document")
public class FleetDocumentEntity implements TenantEntity<FleetDocument> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Version
    private long version;

    @Column(name = "type_id", nullable = false, updatable = false)
    private Long typeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private DocumentSubject subject;

    @Column(name = "vehicle_id", updatable = false)
    private Long vehicleId;

    @Column(name = "driver_id", updatable = false)
    private Long driverId;

    @Column(length = 60)
    private String number;

    @Column(length = 80)
    private String issuer;

    @Column(name = "issued_on")
    private LocalDate issuedOn;

    @Column(name = "expires_on")
    private LocalDate expiresOn;

    @Column(name = "replaces_id", updatable = false)
    private Long replacesId;

    @Column(nullable = false)
    private boolean superseded;

    @Column(length = 500)
    private String notes;

    /** The outflow that paid this document, when it was renewed by a payment (ADR SaaS-014). */
    @Column(name = "transaction_id", updatable = false)
    private Long transactionId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FleetDocumentEntity() {
    }

    /** New document (or renewal when {@code d.replacesId()} is set): type, owner and chain are fixed here. */
    public FleetDocumentEntity(long organisationId, FleetDocument d, Instant now) {
        this.organisationId = organisationId;
        this.typeId = d.typeId();
        this.subject = d.subject();
        this.vehicleId = d.vehicleId();
        this.driverId = d.driverId();
        this.replacesId = d.replacesId();
        this.createdAt = now;
        apply(d, now);
    }

    /** Marks a new document as paid by an outflow (before it is inserted). */
    public FleetDocumentEntity paidBy(Long transaction) {
        this.transactionId = transaction;
        return this;
    }

    public Long getTransactionId() {
        return transactionId;
    }

    @Override
    public FleetDocument toDomain(CurrencyUnit currency) {
        return new FleetDocument(id, version, typeId, subject, vehicleId, driverId, number, issuer, issuedOn, expiresOn,
                replacesId, superseded, notes);
    }

    /** The details only (number, issuer, dates, notes); type, owner and chain are never copied. */
    @Override
    public void apply(FleetDocument d, Instant now) {
        number = d.number();
        issuer = d.issuer();
        issuedOn = d.issuedOn();
        expiresOn = d.expiresOn();
        notes = d.notes();
        updatedAt = now;
    }

    public void supersede(boolean value, Instant now) {
        superseded = value;
        updatedAt = now;
    }

    @Override
    public Long getId() { return id; }
    @Override
    public Long getOrganisationId() { return organisationId; }
    @Override
    public long getVersion() { return version; }
    public Long getTypeId() { return typeId; }
    public DocumentSubject getSubject() { return subject; }
    public Long getReplacesId() { return replacesId; }
    public boolean isSuperseded() { return superseded; }
    public Instant getCreatedAt() { return createdAt; }

    public Long ownerId() {
        return subject == DocumentSubject.VEHICLE ? vehicleId : driverId;
    }
}
