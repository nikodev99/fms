package org.gu.fms.server.platform.crud;

import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Values put in message arguments (field errors, alerts) the way the desktop shows them: the web inserts the argument
 * as it comes, so a date argument is already a French date and an amount already "15 000 FCFA".
 */
public final class DisplayFormats {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private DisplayFormats() {
    }

    public static String date(LocalDate date) {
        return date == null ? "" : DATE.format(date);
    }

    public static String money(Money money) {
        return money == null ? "" : money(money.minor(), money.currency());
    }

    /** "1 500 000 FCFA" (XAF and XOF), "12,50 EUR" otherwise; grouping as the web's fr-FR format. */
    public static String money(long minor, CurrencyUnit currency) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.FRANCE);
        format.setMinimumFractionDigits(currency.fractionDigits());
        format.setMaximumFractionDigits(currency.fractionDigits());
        String number = format.format(BigDecimal.valueOf(minor, currency.fractionDigits()));
        String unit = "XAF".equals(currency.code()) || "XOF".equals(currency.code()) ? "FCFA" : currency.code();
        return number + " " + unit;
    }
}
