package org.gu.fms.server.vehicle.api;

import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.domain.vehicle.AcquisitionMethod;
import org.gu.fms.domain.vehicle.Vehicle;
import org.gu.fms.domain.vehicle.VehicleStatus;

import java.time.LocalDate;

/**
 * Body of POST /api/vehicles and PUT /api/vehicles/{id}. No validation annotations on purpose: every rule lives in
 * the shared domain ({@code VehicleRules}) so the desktop and the SaaS refuse exactly the same inputs.
 *
 * @param version        version the client loaded (PUT only; ignored on POST)
 * @param purchasePrice  minor units of the organisation currency (XAF: francs)
 * @param repairThreshold minor units of the organisation currency
 */
public record VehicleRequest(
        Long version,
        String registration,
        String make,
        String model,
        Long categoryId,
        VehicleStatus status,
        LocalDate acquisitionDate,
        LocalDate serviceDate,
        AcquisitionMethod acquisitionMethod,
        Long purchasePrice,
        Long currentMileage,
        Long repairThreshold,
        String notes) {

    /** New vehicles default to ACTIVE, as on the desktop. */
    public Vehicle toDomain(Long id, long currentVersion, CurrencyUnit currency) {
        return new Vehicle(id, currentVersion, registration, make, model, categoryId,
                status == null ? VehicleStatus.ACTIVE : status, acquisitionDate, serviceDate, acquisitionMethod,
                money(purchasePrice, currency), currentMileage, money(repairThreshold, currency), notes);
    }

    private static Money money(Long minor, CurrencyUnit currency) {
        return minor == null ? null : Money.of(minor, currency);
    }
}
