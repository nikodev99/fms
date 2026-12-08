package org.gu.fms.server.doc;

import org.gu.fms.domain.document.DocumentRules;
import org.gu.fms.domain.document.DocumentStatus;
import org.gu.fms.domain.document.DocumentType.DocumentSubject;
import org.gu.fms.domain.document.FleetDocument;
import org.gu.fms.domain.driver.Driver;
import org.gu.fms.domain.vehicle.VehicleStatus;
import org.gu.fms.server.doc.api.ComplianceRowView;
import org.gu.fms.server.doc.api.DocumentView;
import org.gu.fms.server.driver.DriverAssignmentEntity;
import org.gu.fms.server.driver.DriverAssignmentRepository;
import org.gu.fms.server.driver.DriverEntity;
import org.gu.fms.server.driver.DriverRepository;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.settings.FleetPreferencesService;
import org.gu.fms.server.vehicle.VehicleEntity;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Document compliance of the fleet (desktop ComplianceService): for every vehicle in the fleet (not sold, not inactive)
 * and every driver not gone, every mandatory active type, plus the current documents of optional types.
 * The documents of a vehicle include those of the drivers who drive it today: an expired licence makes the vehicle
 * non-compliant.
 */
@Service
@Transactional(readOnly = true)
public class ComplianceService {

    private final DocumentService documents;
    private final DocumentTypeRepository types;
    private final VehicleRepository vehicles;
    private final DriverRepository drivers;
    private final DriverAssignmentRepository assignments;
    private final FleetPreferencesService preferences;
    private final OrganizationService organisations;

    public ComplianceService(DocumentService documents, DocumentTypeRepository types, VehicleRepository vehicles,
                             DriverRepository drivers, DriverAssignmentRepository assignments,
                             FleetPreferencesService preferences, OrganizationService organisations) {
        this.documents = documents;
        this.types = types;
        this.vehicles = vehicles;
        this.drivers = drivers;
        this.assignments = assignments;
        this.preferences = preferences;
        this.organisations = organisations;
    }

    public List<ComplianceRowView> rows() {
        OrganizationEntity org = organisations.current();
        LocalDate today = organisations.today(org);
        long alertDays = preferences.current().documentAlertDays();
        Map<String, DocumentView> current = documents.currentViews(org);
        List<DocumentTypeEntity> allTypes = types.findByOrganisationIdOrderBySubjectAscNameAsc(org.getId());
        List<ComplianceRowView> rows = new ArrayList<>();

        Map<Long, VehicleEntity> exploited = new LinkedHashMap<>();
        for (VehicleEntity v : vehicles.findByOrganisationIdOrderByRegistrationAsc(org.getId())) {
            if (v.getStatus() == VehicleStatus.SOLD || v.getStatus() == VehicleStatus.INACTIVE) {
                continue;
            }
            exploited.put(v.getId(), v);
            Owner owner = new Owner(DocumentSubject.VEHICLE, v.getId(), v.getRegistration(),
                    v.getStatus() == VehicleStatus.ACTIVE, List.of(v.getId()), v.getRegistration());
            addRows(rows, owner, allTypes, current, today, alertDays);
        }
        Map<Long, List<Long>> driven = new HashMap<>();
        for (DriverAssignmentEntity a : assignments.findActiveOn(org.getId(), today)) {
            if (exploited.containsKey(a.getVehicleId())) {
                List<Long> ids = driven.computeIfAbsent(a.getDriverId(), k -> new ArrayList<>());
                if (!ids.contains(a.getVehicleId())) {
                    ids.add(a.getVehicleId());
                }
            }
        }
        for (DriverEntity d : drivers.findByOrganisationIdOrderByLastNameAscFirstNameAsc(org.getId())) {
            if (d.getStatus() == Driver.DriverStatus.LEFT) {
                continue;
            }
            List<Long> ids = driven.getOrDefault(d.getId(), List.of());
            String label = ids.stream().map(id -> exploited.get(id).getRegistration()).collect(Collectors.joining(", "));
            Owner owner = new Owner(DocumentSubject.DRIVER, d.getId(), d.displayName(),
                    d.getStatus() == Driver.DriverStatus.ACTIVE, ids, label);
            addRows(rows, owner, allTypes, current, today, alertDays);
        }
        return rows;
    }

    private record Owner(DocumentSubject subject, long id, String label, boolean inService, List<Long> vehicleIds,
                         String vehicleLabel) {
    }

    private static void addRows(List<ComplianceRowView> rows, Owner owner, List<DocumentTypeEntity> allTypes,
                                Map<String, DocumentView> current, LocalDate today, long alertDays) {
        for (DocumentTypeEntity type : allTypes) {
            if (type.getSubject() != owner.subject()) {
                continue;
            }
            String key = owner.subject() + ":" + owner.id() + ":" + type.getId();
            DocumentView doc = current.get(key);
            boolean mandatory = type.isMandatory() && type.isActive();
            FleetDocument domain = doc == null ? null : new FleetDocument(doc.id(), doc.version(), doc.typeId(),
                    doc.subject(), null, null, doc.number(), doc.issuer(), doc.issuedOn(), doc.expiresOn(),
                    doc.replacesId(), false, doc.notes());
            DocumentStatus status = DocumentRules.status(domain, mandatory, today, alertDays);
            if (status == null) {
                continue;                   // optional type without a document: nothing to follow
            }
            rows.add(new ComplianceRowView(key, owner.subject(), owner.id(), owner.label(), owner.inService(),
                    owner.vehicleIds(), owner.vehicleLabel(), type.getId(), type.getName(), mandatory, doc, status,
                    DocumentRules.daysLeft(domain, today)));
        }
    }
}
