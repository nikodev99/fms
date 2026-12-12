package org.gu.fms.domain.fund;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;

import java.util.ArrayList;
import java.util.List;

/** Règles d'un impôt ou d'une taxe de l'entreprise. */
public final class CompanyTaxRules {

    public static final int NAME_MAX = 80;
    public static final int NOTES_MAX = 500;

    private CompanyTaxRules() {
    }

    public static CompanyTax normalize(CompanyTax t) {
        return t.normalized(TextRules.normalizeSpaces(t.name()), TextRules.normalize(t.notes()));
    }

    public static List<FieldError> validate(CompanyTax t) {
        List<FieldError> errors = new ArrayList<>();
        TextRules.requireText(errors, "name", t.name(), NAME_MAX);
        TextRules.required(errors, "amount", t.amount());
        TextRules.positive(errors, "amount", t.amount());
        TextRules.required(errors, "periodicity", t.periodicity());
        TextRules.maxLength(errors, "notes", t.notes(), NOTES_MAX);
        return errors;
    }
}
