package org.gu.fms.server.settings;

import org.gu.fms.server.driver.DriverAssignmentRepository;
import org.gu.fms.server.driver.DriverRepository;
import org.gu.fms.server.finance.TreasuryHistory;
import org.gu.fms.server.main.MaintenanceEventRepository;
import org.gu.fms.server.org.OrganizationEntity;
import org.springframework.stereotype.Component;

/**
 * Amounts recorded by the modules, stored in minor units of the organisation currency: once one exists, the currency
 * (and its number of decimals) cannot change any more. Drivers (salary, daily target, deposit), assignments (expected
 * daily collection), interventions (cost), treasury (opening balances, ledger), payslips and loans.
 */
@Component
public class RecordedAmounts {

    private final DriverRepository drivers;
    private final DriverAssignmentRepository assignments;
    private final MaintenanceEventRepository events;
    private final TreasuryHistory treasury;

    public RecordedAmounts(DriverRepository drivers, DriverAssignmentRepository assignments,
                           MaintenanceEventRepository events, TreasuryHistory treasury) {
        this.drivers = drivers;
        this.assignments = assignments;
        this.events = events;
        this.treasury = treasury;
    }

    public boolean any(OrganizationEntity org) {
        long id = org.getId();
        return drivers.existsByOrganisationIdAndFixedSalaryIsNotNull(id)
                || drivers.existsByOrganisationIdAndDailyTargetIsNotNull(id)
                || drivers.existsByOrganisationIdAndDepositAgreedIsNotNull(id)
                || assignments.existsByOrganisationIdAndExpectedDailyIsNotNull(id)
                || events.existsByOrganisationId(id)
                || treasury.amountsRecorded(org);
    }
}
