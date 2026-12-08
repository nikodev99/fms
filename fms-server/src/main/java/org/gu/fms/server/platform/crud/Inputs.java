package org.gu.fms.server.platform.crud;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.Percent;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * Conversions of request values into domain values. JSON carries percentages as decimal numbers (15.5 = 15,5 %)
 * and amounts as integers in minor units; a value the domain type cannot hold becomes a field error, not a 500.
 */
public final class Inputs {

    private Inputs() {
    }

    /** Null stays null (the domain rules decide whether it is required). */
    public static Percent percent(String field, BigDecimal value) {
        if (value == null) {
            return null;
        }
        try {
            return new Percent(value);
        } catch (IllegalArgumentException e) {
            throw ValidationException.of(FieldError.of(field, "validation.percent"));
        }
    }

    public static Money money(Long minor, CurrencyUnit currency) {
        return minor == null ? null : Money.of(minor, currency);
    }

    public static Long minor(Money money) {
        return money == null ? null : money.minor();
    }

    public static BigDecimal value(Percent percent) {
        return percent == null ? null : percent.value();
    }

    public static Integer basisPoints(Percent percent) {
        return percent == null ? null : Math.toIntExact(percent.basisPoints());
    }

    public static Percent ofBasisPoints(Integer basisPoints) {
        return basisPoints == null ? null : Percent.ofBasisPoints(basisPoints);
    }

    /** ISO date of a query parameter (yyyy-MM-dd); a malformed one is a field error, not a 500. */
    public static LocalDate date(String field, String text) {
        if (text == null || text.isBlank()) {
            throw ValidationException.of(FieldError.of(field, "validation.required"));
        }
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            throw ValidationException.of(FieldError.of(field, "validation.date"));
        }
    }
}
