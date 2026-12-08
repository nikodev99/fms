package org.gu.fms.server.main;

import org.gu.fms.domain.maintenance.MaintenanceEvent;
import org.gu.fms.domain.maintenance.MaintenanceEvent.MaintenanceKind;
import org.gu.fms.domain.maintenance.RepairAssessment;
import org.gu.fms.domain.money.Money;
import org.gu.fms.domain.vehicle.Vehicle;
import org.gu.fms.server.main.api.RepairView;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.settings.FleetPreferencesService;
import org.gu.fms.server.settings.SettingsAccess;
import org.gu.fms.server.subscription.FmsFeatures;
import org.gu.fms.server.vehicle.VehicleEntity;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Accumulated repairs per vehicle compared with its threshold (desktop RepairThresholdService), computed on each
 * read. The total is on every plan; the comparison with the threshold is Standard ({@link FmsFeatures#REPAIR_THRESHOLD}).
 * Repairs recorded before the start date (desktop opening entries) are not in the SaaS yet.
 */
@Service
@Transactional(readOnly = true)
public class RepairService {

    private final VehicleRepository vehicles;
    private final MaintenanceEventRepository events;
    private final FleetPreferencesService preferences;
    private final OrganizationService organisations;
    private final SettingsAccess access;

    public RepairService(VehicleRepository vehicles, MaintenanceEventRepository events,
                         FleetPreferencesService preferences, OrganizationService organisations,
                         SettingsAccess access) {
        this.vehicles = vehicles;
        this.events = events;
        this.preferences = preferences;
        this.organisations = organisations;
        this.access = access;
    }

    /** Vehicles closest to their threshold first, then by total. */
    public List<RepairView> list() {
        OrganizationEntity org = organisations.current();
        boolean entitled = access.hasFeature(FmsFeatures.REPAIR_THRESHOLD);
        var warnAt = preferences.current().repairWarningPercent();
        Map<Long, List<MaintenanceEvent>> byVehicle = events.findByOrganisationIdOrderByDateDescIdDesc(org.getId())
                .stream().map(e -> e.toDomain(org.currencyUnit()))
                .collect(Collectors.groupingBy(MaintenanceEvent::vehicleId));
        Money zero = Money.zero(org.currencyUnit());
        List<RepairView> rows = new ArrayList<>();
        for (VehicleEntity entity : vehicles.findByOrganisationIdOrderByRegistrationAsc(org.getId())) {
            Vehicle v = entity.toDomain(org.currencyUnit());
            List<MaintenanceEvent> list = byVehicle.getOrDefault(v.id(), List.of());
            long repairs = list.stream().filter(e -> e.counts() && e.kind() == MaintenanceKind.REPAIR).count();
            RepairAssessment a = RepairAssessment.of(list, zero, entitled ? v.repairThreshold() : null, warnAt);
            rows.add(new RepairView(v.id(), v.registration(), v.status(), entity.getPurchasePrice(), repairs,
                    a.total().minor(), entitled ? entity.getRepairThreshold() : null,
                    entitled ? a.usedPercent() : null, entitled ? a.level() : null, entitled, org.getCurrency()));
        }
        rows.sort(Comparator.comparing(RepairView::usedPercent, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(RepairView::total, Comparator.reverseOrder()));
        return rows;
    }
}
