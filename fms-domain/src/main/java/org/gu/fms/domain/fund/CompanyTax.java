package org.gu.fms.domain.fund;

import org.gu.fms.domain.money.Money;

/**
 * Impôt ou taxe de l'entreprise auquel le propriétaire est soumis (patente, impôt forfaitaire, taxe de stationnement…),
 * ADR SaaS-010. Le montant est celui que le propriétaire saisit : l'application n'invente aucun taux (instructions §19).
 * L'enveloppe Taxes en reçoit la part de chaque jour.
 *
 * @param amount montant dû par période
 */
public record CompanyTax(Long id, long version, String name, Money amount, TaxPeriodicity periodicity, boolean active,
                         String notes) {

    public CompanyTax withIdentity(long newId, long newVersion) {
        return new CompanyTax(newId, newVersion, name, amount, periodicity, active, notes);
    }

    CompanyTax normalized(String nName, String nNotes) {
        return new CompanyTax(id, version, nName, amount, periodicity, active, nNotes);
    }
}
