package org.gu.fms.server.alert;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.vehicle.VehicleStatus;
import org.gu.fms.server.driver.DriverService;
import org.gu.fms.server.settings.ModuleArea;
import org.gu.fms.server.settings.SettingsAccess;
import org.gu.fms.server.vehicle.VehicleService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The second way out of a critical alert (desktop AlertGate.outOfService): the vehicle is IMMOBILISED (document) or
 * UNDER_MAINTENANCE (overdue service), the driver SUSPENDED. The alert is looked up again on the server: only a
 * current critical alert about a vehicle or a driver can be used, and only by a role that can change the fleet.
 */
@Service
public class OutOfServiceService {

    private final AlertService alerts;
    private final VehicleService vehicles;
    private final DriverService drivers;
    private final SettingsAccess access;

    public OutOfServiceService(AlertService alerts, VehicleService vehicles, DriverService drivers,
                               SettingsAccess access) {
        this.alerts = alerts;
        this.vehicles = vehicles;
        this.drivers = drivers;
        this.access = access;
    }

    /** Returns the name of the vehicle (registration) or of the driver put out of service. */
    @Transactional
    public String apply(String key) {
        access.requireEdit(ModuleArea.FLEET);
        AppAlert alert = alerts.collect().stream()
                .filter(a -> a.key().equals(key) && a.critical())
                .findFirst()
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "alert.outOfService.gone")));
        String reason = "alert:" + key;
        if (alert.vehicleId() != null) {
            VehicleStatus status = alert.kind() == AppAlert.Kind.MAINTENANCE
                    ? VehicleStatus.UNDER_MAINTENANCE : VehicleStatus.IMMOBILISED;
            return vehicles.changeStatus(alert.vehicleId(), status, reason);
        }
        if (alert.driverId() != null) {
            return drivers.suspend(alert.driverId(), reason);
        }
        throw ValidationException.of(FieldError.of(null, "alert.outOfService.notApplicable"));
    }
}
