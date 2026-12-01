package org.gu.fms.server.vehicle.api;

import org.gu.fms.domain.vehicle.AcquisitionMethod;
import org.gu.fms.domain.vehicle.VehicleStatus;
import org.gu.fms.server.vehicle.VehicleEntity;

import java.time.Instant;
import java.time.LocalDate;

/** JSON shape of a vehicle. Amounts in minor units of {@code currency}. Also used as the audit snapshot. */
public record VehicleView(
        long id,
        long version,
        String registration,
        String make,
        String model,
        long categoryId,
        String categoryName,
        VehicleStatus status,
        LocalDate acquisitionDate,
        LocalDate serviceDate,
        AcquisitionMethod acquisitionMethod,
        Long purchasePrice,
        Long currentMileage,
        Long repairThreshold,
        String notes,
        String currency,
        Instant createdAt,
        Instant updatedAt) {

    public static VehicleView of(VehicleEntity e, String categoryName, String currency) {
        return new VehicleView(e.getId(), e.getVersion(), e.getRegistration(), e.getMake(), e.getModel(),
                e.getCategoryId(), categoryName, e.getStatus(), e.getAcquisitionDate(), e.getServiceDate(),
                e.getAcquisitionMethod(), e.getPurchasePrice(), e.getCurrentMileage(), e.getRepairThreshold(),
                e.getNotes(), currency, e.getCreatedAt(), e.getUpdatedAt());
    }
}
