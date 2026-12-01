package org.gu.fms.server.subscription;

import com.globalunderscore.subscription.core.model.LimitKey;
import com.globalunderscore.subscription.core.model.SubscriberId;
import com.globalunderscore.subscription.core.spi.UsageMeter;
import org.gu.fms.server.vehicle.VehicleFleetRules;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.stereotype.Component;

/** Usage of the "active_vehicles" plan limit: vehicles still in the fleet (see {@link VehicleFleetRules}). */
@Component
public class ActiveVehiclesMeter implements UsageMeter {

    public static final LimitKey KEY = LimitKey.of("active_vehicles");

    private final VehicleRepository vehicles;

    public ActiveVehiclesMeter(VehicleRepository vehicles) {
        this.vehicles = vehicles;
    }

    @Override
    public LimitKey limitKey() {
        return KEY;
    }

    @Override
    public long currentUsage(SubscriberId subscriberId) {
        return vehicles.countByOrganisationIdAndStatusNotIn(Long.parseLong(subscriberId.value()), VehicleFleetRules.NOT_COUNTED);
    }
}
