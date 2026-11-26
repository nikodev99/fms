package org.gu.fms.desktop.features.collection;

import org.gu.fms.domain.collection.DriverBalance;
import org.gu.fms.domain.driver.Driver;
import org.gu.fms.domain.money.Money;

/**
 * Ligne de l'écran Comptes chauffeurs : un chauffeur, ses soldes et sa caution détenue (dette de l'entreprise envers
 * lui, jamais compensée automatiquement avec ce qu'il doit).
 */
public record DriverAccountRow(Driver driver, DriverBalance balance, Money deposit) {
}