package org.gu.fms.domain.finance;

/**
 * Billet ou pièce d'une devise, en unités mineures (francs pour le XAF).
 *
 * @param kind  NOTE (billet) ou COIN (pièce) : la même valeur peut exister sous les deux formes (500 F)
 */
public record CashDenomination(Kind kind, long value) {

    public enum Kind { NOTE, COIN }
}
