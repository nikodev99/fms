package org.gu.fms.domain.vehicle;

import org.gu.fms.domain.money.Money;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Véhicule de la flotte (instructions §4.1).
 * <p>
 * Immuable. {@code id} est nul tant que le véhicule n'est pas enregistré ;
 * {@code version} sert au verrouillage optimiste (deux modifications concurrentes ne s'écrasent pas).
 * Un véhicule n'est jamais supprimé : il passe au statut INACTIVE ou SOLD et reste consultable.
 * <p>
 * {@code categoryId} référence une {@link VehicleCategory} définie par l'utilisateur ; obligatoire
 * (contrôlé par {@link VehicleRules}), nul seulement pendant la saisie.
 * <p>
 * {@code serviceDate} (date de mise en service) : premier jour où le véhicule travaille pour la flotte. Aucun versement
 * n'est attendu avant ; obligatoire pour l'enregistrer (rien n'est déduit d'une autre date).
 * <p>
 * Champs encore à venir (autres modules) : valeur de revente estimée.
 * Le chauffeur affecté et le coût cumulé des réparations sont calculés depuis les affectations et l'entretien.
 */
public record Vehicle(
        Long id,
        long version,
        String registration,
        String make,
        String model,
        Long categoryId,
        VehicleStatus status,
        LocalDate acquisitionDate,
        LocalDate serviceDate,
        AcquisitionMethod acquisitionMethod,
        Money purchasePrice,
        Long currentMileage,
        Money repairThreshold,
        String notes
) {
    public Vehicle {
        Objects.requireNonNull(status, "status");
    }

    public boolean isNew() {
        return id == null;
    }

    /** Vrai si le véhicule est en service ce jour-là (mise en service renseignée et atteinte). */
    public boolean inServiceOn(LocalDate day) {
        return serviceDate != null && !day.isBefore(serviceDate);
    }

    public String displayName() {
        return registration + " — " + make + " " + model;
    }

    public Vehicle withStatus(VehicleStatus newStatus) {
        return new Vehicle(id, version, registration, make, model, categoryId, newStatus, acquisitionDate,
                serviceDate, acquisitionMethod, purchasePrice, currentMileage, repairThreshold, notes);
    }

    /** Copie avec un nouveau kilométrage (relevé lors d'une intervention d'entretien). */
    public Vehicle withMileage(Long newMileage) {
        return new Vehicle(id, version, registration, make, model, categoryId, status, acquisitionDate,
                serviceDate, acquisitionMethod, purchasePrice, newMileage, repairThreshold, notes);
    }

    /** Copie avec l'identité attribuée par la base après enregistrement. */
    public Vehicle withIdentity(long newId, long newVersion) {
        return new Vehicle(newId, newVersion, registration, make, model, categoryId, status, acquisitionDate,
                serviceDate, acquisitionMethod, purchasePrice, currentMileage, repairThreshold, notes);
    }

    /** Copie avec les champs texte normalisés (voir {@link VehicleRules#normalize(Vehicle)}). */
    Vehicle withText(String newRegistration, String newMake, String newModel, String newNotes) {
        return new Vehicle(id, version, newRegistration, newMake, newModel, categoryId, status, acquisitionDate,
                serviceDate, acquisitionMethod, purchasePrice, currentMileage, repairThreshold, newNotes);
    }

    /** Statuts d'un véhicule (instructions §4.1). */
    public enum VehicleStatus {
        ACTIVE,
        UNDER_MAINTENANCE,
        TEMPORARILY_UNAVAILABLE,
        IMMOBILISED,
        SOLD,
        INACTIVE;

        /** Le véhicule peut-il générer des versements aujourd'hui ? */
        public boolean isOperational() {
            return this == ACTIVE;
        }

        /** Statut de fin de vie : le véhicule reste consultable, mais ne revient pas en exploitation. */
        public boolean isRetired() {
            return this == SOLD;
        }
    }

    /** Mode d'acquisition (instructions §4.1). Le détail du financement vit dans le module Prêts. */
    public enum AcquisitionMethod {
        CASH,
        LOAN,
        OTHER
    }
}
