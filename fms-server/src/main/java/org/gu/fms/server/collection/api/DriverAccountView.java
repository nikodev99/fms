package org.gu.fms.server.collection.api;

import org.gu.fms.domain.driver.Driver;

/**
 * A driver account (what he owes the business), per rubric. A negative shortage is a credit of the driver (surpluses
 * not used yet); the total due adds the rubrics capped at zero (Excel rule).
 */
public record DriverAccountView(long driverId, String driverName, Driver.DriverStatus status, long shortage, long advance,
                                long otherDebt, long totalDue, long credit, String currency) {
}
