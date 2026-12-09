package org.gu.fms.domain.finance;

/** Nombre de billets ou de pièces d'une valeur comptés à une clôture de caisse. */
public record CashCountLine(CashDenomination.Kind kind, long value, long quantity) {

    public long amount() {
        return value * quantity;
    }
}
