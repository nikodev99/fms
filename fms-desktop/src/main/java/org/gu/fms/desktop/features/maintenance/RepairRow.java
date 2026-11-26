package org.gu.fms.desktop.features.maintenance;

import org.gu.fms.domain.maintenance.RepairAssessment;
import org.gu.fms.domain.money.Money;
import org.gu.fms.domain.vehicle.Vehicle;

/**
 * Ligne de l'écran « Seuils de réparation » : un véhicule et son cumul de réparations.
 *
 * @param beforeStart réparations reprises à l'ouverture (payées avant la date de démarrage), comprises dans le cumul
 */
public record RepairRow(Vehicle vehicle, RepairAssessment assessment, long repairCount, Money beforeStart) {
}
