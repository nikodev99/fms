package org.gu.fms.server.finance;

import org.gu.fms.server.driver.DriverEntity;
import org.gu.fms.server.driver.DriverRepository;
import org.gu.fms.server.vehicle.VehicleEntity;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.stream.Collectors;

/** Names shown beside the ids in the treasury views (one query per table, never one per row). */
@Component
public class TreasuryNames {

    public record Names(Map<Long, String> accounts, Map<Long, String> categories, Map<Long, String> vehicles,
                        Map<Long, String> drivers) {

        public String account(Long id) {
            return id == null ? null : accounts.getOrDefault(id, "?");
        }

        public String category(Long id) {
            return id == null ? null : categories.getOrDefault(id, "?");
        }

        public String vehicle(Long id) {
            return id == null ? null : vehicles.getOrDefault(id, "?");
        }

        public String driver(Long id) {
            return id == null ? null : drivers.getOrDefault(id, "?");
        }
    }

    private final FinancialAccountRepository accounts;
    private final TransactionCategoryRepository categories;
    private final VehicleRepository vehicles;
    private final DriverRepository drivers;

    public TreasuryNames(FinancialAccountRepository accounts, TransactionCategoryRepository categories,
                         VehicleRepository vehicles, DriverRepository drivers) {
        this.accounts = accounts;
        this.categories = categories;
        this.vehicles = vehicles;
        this.drivers = drivers;
    }

    public Names load(long organisationId) {
        return new Names(
                accounts.findByOrganisationIdOrderByIdAsc(organisationId).stream()
                        .collect(Collectors.toMap(FinancialAccountEntity::getId, FinancialAccountEntity::getName)),
                categories.findByOrganisationIdOrderByDirectionAscSystemDescNameAsc(organisationId).stream()
                        .collect(Collectors.toMap(TransactionCategoryEntity::getId, TransactionCategoryEntity::getName)),
                vehicles.findByOrganisationIdOrderByRegistrationAsc(organisationId).stream()
                        .collect(Collectors.toMap(VehicleEntity::getId, VehicleEntity::getRegistration)),
                drivers.findByOrganisationIdOrderByLastNameAscFirstNameAsc(organisationId).stream()
                        .collect(Collectors.toMap(DriverEntity::getId, DriverEntity::displayName)));
    }
}