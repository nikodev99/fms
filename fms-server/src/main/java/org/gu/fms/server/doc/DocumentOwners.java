package org.gu.fms.server.doc;

import org.gu.fms.domain.document.DocumentType.DocumentSubject;
import org.gu.fms.server.driver.DriverEntity;
import org.gu.fms.server.driver.DriverRepository;
import org.gu.fms.server.vehicle.VehicleEntity;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.stream.Collectors;

/** Owners of documents (vehicles and drivers of the organisation) and the labels shown for them. */
@Component
public class DocumentOwners {

    private final VehicleRepository vehicles;
    private final DriverRepository drivers;

    public DocumentOwners(VehicleRepository vehicles, DriverRepository drivers) {
        this.vehicles = vehicles;
        this.drivers = drivers;
    }

    public boolean exists(long organisationId, DocumentSubject subject, long ownerId) {
        return subject == DocumentSubject.VEHICLE
                ? vehicles.findByIdAndOrganisationId(ownerId, organisationId).isPresent()
                : drivers.findByIdAndOrganisationId(ownerId, organisationId).isPresent();
    }

    /** Labels of every owner of the organisation: registration for a vehicle, « NAME First name » for a driver. */
    public Labels labels(long organisationId) {
        return new Labels(
                vehicles.findByOrganisationIdOrderByRegistrationAsc(organisationId).stream()
                        .collect(Collectors.toMap(VehicleEntity::getId, VehicleEntity::getRegistration, (a, b) -> a)),
                drivers.findByOrganisationIdOrderByLastNameAscFirstNameAsc(organisationId).stream()
                        .collect(Collectors.toMap(DriverEntity::getId, DriverEntity::displayName, (a, b) -> a)));
    }

    public record Labels(Map<Long, String> vehicles, Map<Long, String> drivers) {
        public String of(DocumentSubject subject, Long ownerId) {
            return (subject == DocumentSubject.VEHICLE ? vehicles : drivers).getOrDefault(ownerId, "?");
        }
    }
}
