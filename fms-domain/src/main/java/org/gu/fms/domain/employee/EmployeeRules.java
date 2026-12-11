package org.gu.fms.domain.employee;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;

import java.util.ArrayList;
import java.util.List;

/** Contrôles d'une fiche employée (mêmes longueurs que la fiche chauffeur). */
public final class EmployeeRules {

    public static final int NAME_MAX = 60;
    public static final int JOB_MAX = 60;
    public static final int PHONE_MAX = 30;
    public static final int NOTES_MAX = 1000;
    public static final int CHILDREN_MAX = 20;

    private EmployeeRules() {
    }

    public static Employee normalize(Employee e) {
        return new Employee(e.id(), e.version(), upper(TextRules.normalizeSpaces(e.lastName())),
                TextRules.normalizeSpaces(e.firstName()), TextRules.normalizeSpaces(e.jobTitle()),
                TextRules.normalizeSpaces(e.phone()), e.userId(), e.hireDate(), e.endDate(), e.status(),
                e.monthlySalary(), e.cnssSubject(), e.cnssSubject() ? TextRules.normalizeSpaces(e.cnssNumber()) : null,
                e.itsSubject(), e.maritalStatus(), e.dependentChildren(), TextRules.normalize(e.notes()));
    }

    public static List<FieldError> validate(Employee e, java.time.LocalDate today) {
        List<FieldError> errors = new ArrayList<>();
        TextRules.required(errors, "lastName", e.lastName());
        TextRules.maxLength(errors, "lastName", e.lastName(), NAME_MAX);
        TextRules.maxLength(errors, "firstName", e.firstName(), NAME_MAX);
        TextRules.required(errors, "jobTitle", e.jobTitle());
        TextRules.maxLength(errors, "jobTitle", e.jobTitle(), JOB_MAX);
        TextRules.maxLength(errors, "phone", e.phone(), PHONE_MAX);
        if (e.phone() != null) {
            TextRules.phone(errors, "phone", e.phone());
        }
        TextRules.maxLength(errors, "cnssNumber", e.cnssNumber(), 30);
        TextRules.maxLength(errors, "notes", e.notes(), NOTES_MAX);
        TextRules.required(errors, "monthlySalary", e.monthlySalary());
        TextRules.positive(errors, "monthlySalary", e.monthlySalary());
        TextRules.required(errors, "hireDate", e.hireDate());
        if (e.hireDate() != null && e.hireDate().isAfter(today)) {
            errors.add(FieldError.of("hireDate", "validation.notInFuture"));
        }
        if (e.hireDate() != null && e.endDate() != null && e.endDate().isBefore(e.hireDate())) {
            errors.add(FieldError.of("endDate", "employee.endBeforeHire"));
        }
        if (e.dependentChildren() != null && (e.dependentChildren() < 0 || e.dependentChildren() > CHILDREN_MAX)) {
            errors.add(FieldError.of("dependentChildren", "validation.range", 0, CHILDREN_MAX));
        }
        return errors;
    }

    private static String upper(String s) {
        return s == null ? null : s.toUpperCase(java.util.Locale.ROOT);
    }
}
