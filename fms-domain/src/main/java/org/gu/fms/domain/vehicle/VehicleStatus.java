package org.gu.fms.domain.vehicle;

/**
 * Statuts d'un véhicule (instructions §4.1).
 */
public enum VehicleStatus {
    ACTIVE,
    UNDER_MAINTENANCE,
    TEMPORARILY_UNAVAILABLE,
    IMMOBILISED,
    SOLD,
    INACTIVE;

    /**
     * Le véhicule peut-il générer des versements aujourd'hui ?
     */
    public boolean isOperational() {
        return this == ACTIVE;
    }

    /**
     * Statut de fin de vie : le véhicule reste consultable, mais ne revient pas en exploitation.
     */
    public boolean isRetired() {
        return this == SOLD;
    }
}
