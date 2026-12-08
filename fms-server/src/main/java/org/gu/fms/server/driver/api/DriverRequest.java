package org.gu.fms.server.driver.api;

import org.gu.fms.domain.driver.Driver;
import org.gu.fms.domain.driver.MaritalStatus;
import org.gu.fms.domain.driver.PayScheme;
import org.gu.fms.server.platform.crud.VersionedRequest;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Body of POST /api/drivers and PUT /api/drivers/{id}. No validation annotation: every rule is the shared
 * {@code DriverRules}, so the desktop and the SaaS refuse the same inputs. Boxed types only (Jackson 3 refuses a
 * missing primitive).
 *
 * @param commissionRate percentage of the driver's collections (30.5 = 30,5 %)
 * @param fixedSalary    minor units of the organisation currency; same for dailyTarget and depositAgreed
 */
public record DriverRequest(Long version, String lastName, String firstName, String phone, String address,
                            String idNumber, LocalDate hireDate, Driver.DriverStatus status, PayScheme payScheme,
                            Long fixedSalary, BigDecimal commissionRate, Long dailyTarget, Long depositAgreed,
                            Boolean cnssSubject, String cnssNumber, Boolean itsSubject, MaritalStatus maritalStatus,
                            Integer dependentChildren, String notes) implements VersionedRequest {
}
