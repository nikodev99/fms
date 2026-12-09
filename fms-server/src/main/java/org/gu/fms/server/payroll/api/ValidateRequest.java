package org.gu.fms.server.payroll.api;

/**
 * Figures of the draft the user confirmed on the screen: the validation is refused if they are no longer those of now
 * (a collection, a setting or a driver-account movement changed in between).
 */
public record ValidateRequest(Long expectedGross, Long expectedNetPayable) {
}
