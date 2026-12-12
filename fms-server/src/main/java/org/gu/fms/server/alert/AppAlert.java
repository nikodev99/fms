package org.gu.fms.server.alert;

import java.time.LocalDate;
import java.util.List;

/**
 * Something that needs an update (desktop AppAlert). Texts are message keys with their arguments, translated by the
 * client like field errors.
 *
 * @param route        where it is fixed: "documents", "maintenance", "maintenance-events", "settings", "cash",
 *                     "cash-closings"
 * @param vehicleId    vehicle concerned, for the "out of service" action; null otherwise
 * @param driverId     driver concerned, for the "suspend" action; null otherwise
 * @param date         due date concerned (expiry, maintenance due date); null if none
 * @param canFix       the member's role may change what the alert is about
 * @param blocking     critical and the member can fix it: the application is blocked until it is handled
 * @param outOfService action offered besides "Update": VEHICLE (immobilise / put under maintenance), DRIVER (suspend)
 *                     or null
 */
public record AppAlert(String key, Severity severity, Kind kind, String route, String titleKey, List<Object> titleArgs,
                       String detailKey, List<Object> detailArgs, Long vehicleId, Long driverId, LocalDate date,
                       boolean canFix, boolean blocking, OutOfService outOfService) {

    public enum Severity {
        /** Blocking: a dialog requires the update (or putting the vehicle / driver out of service). */
        CRITICAL,
        WARNING,
        INFO
    }

    public enum Kind {
        /** Starting point to record (start date). */
        SETUP,
        DOCUMENT,
        MAINTENANCE,
        /** Intervention not paid (entirely). */
        PAYMENT,
        /** Daily points not validated. */
        DAILY_POINT,
        /** Closing period ended and not closed. */
        CLOSING,
        /** A fund (GL) below zero: it paid more than it held (ADR SaaS-009). */
        FUND
    }

    public enum OutOfService { VEHICLE, DRIVER }

    public boolean critical() {
        return severity == Severity.CRITICAL;
    }
}
