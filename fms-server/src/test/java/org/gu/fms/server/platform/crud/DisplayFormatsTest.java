package org.gu.fms.server.platform.crud;

import org.gu.fms.domain.money.CurrencyUnit;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Amounts in message arguments, as the web shows them (fr-FR grouping, FCFA for the CFA francs). */
class DisplayFormatsTest {

    @Test
    void cfaFrancs() {
        assertEquals("1 500 000 FCFA", DisplayFormats.money(1_500_000, CurrencyUnit.XAF));
        assertEquals("0 FCFA", DisplayFormats.money(0, CurrencyUnit.XAF));
    }

    @Test
    void currenciesWithDecimals() {
        assertEquals("12,50 EUR", DisplayFormats.money(1250, new CurrencyUnit("EUR", 2)));
    }
}
