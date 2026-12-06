package org.gu.fms.domain.security;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Comptes en ligne (SaaS) : inscription et mot de passe. Le compte est exposé à Internet, la règle du mot de passe
 * est donc plus forte que celle des comptes locaux du logiciel de bureau ({@link UserRules#validatePassword}) :
 * 12 caractères au lieu de 8, toujours au moins une lettre et un chiffre. Le verrouillage après échecs est le même
 * ({@link UserRules#MAX_FAILURES}, {@link UserRules#lockFor}).
 */
public final class AccountRules {

    public static final int PASSWORD_MIN = 12;
    public static final int PASSWORD_MAX = UserRules.PASSWORD_MAX;
    /** Moins de caractères différents que cela : mot de passe répétitif (« aaaa1111aaaa »). */
    public static final int PASSWORD_MIN_DISTINCT = 5;
    /** Longueur maximale d'une adresse e-mail (RFC 5321). */
    public static final int EMAIL_MAX = 254;
    public static final int NAME_MAX = UserRules.NAME_MAX;
    public static final int ORGANISATION_NAME_MAX = 120;
    /** Partie locale de l'e-mail à partir de laquelle on refuse de la retrouver dans le mot de passe. */
    private static final int EMAIL_PART_MIN = 4;

    private AccountRules() {
    }

    /** Adresse e-mail comparée sans tenir compte de la casse : espaces de bord retirés, minuscules. */
    public static String normalizeEmail(String raw) {
        String value = TextRules.normalize(raw);
        return value == null ? null : value.toLowerCase(Locale.ROOT);
    }

    /** Normalise tout sauf le mot de passe, qui est pris tel quel (un espace peut en faire partie). */
    public static SignUp normalize(SignUp s) {
        return new SignUp(TextRules.normalizeSpaces(s.organisationName()), TextRules.normalizeSpaces(s.fullName()),
                normalizeEmail(s.email()), TextRules.normalizeSpaces(s.phone()), s.password());
    }

    /** À appeler sur une demande normalisée. */
    public static List<FieldError> validate(SignUp s) {
        List<FieldError> errors = new ArrayList<>();
        TextRules.requireText(errors, "organisationName", s.organisationName(), ORGANISATION_NAME_MAX);
        TextRules.requireText(errors, "fullName", s.fullName(), NAME_MAX);
        if (s.fullName() != null && s.fullName().chars().anyMatch(Character::isDigit)) {
            errors.add(FieldError.of("fullName", "user.displayName.digits"));
        }
        validateEmail(errors, "email", s.email());
        TextRules.required(errors, "phone", s.phone());
        TextRules.phone(errors, "phone", s.phone());
        errors.addAll(validatePassword("password", s.password(), s.email()));
        return errors;
    }

    public static void validateEmail(List<FieldError> errors, String field, String email) {
        TextRules.requireText(errors, field, email, EMAIL_MAX);
        TextRules.email(errors, field, email);
    }

    /**
     * Mot de passe d'un compte en ligne : {@value #PASSWORD_MIN} à {@value #PASSWORD_MAX} caractères, au moins une
     * lettre et un chiffre, pas trop répétitif, sans la partie locale de l'adresse e-mail.
     *
     * @param email adresse normalisée, ou {@code null} si inconnue
     */
    public static List<FieldError> validatePassword(String field, String password, String email) {
        List<FieldError> errors = new ArrayList<>();
        if (password == null || password.isEmpty()) {
            errors.add(FieldError.of(field, "validation.required"));
            return errors;
        }
        if (password.length() < PASSWORD_MIN || password.length() > PASSWORD_MAX
                || password.chars().noneMatch(Character::isLetter) || password.chars().noneMatch(Character::isDigit)) {
            errors.add(FieldError.of(field, "account.password.weak", PASSWORD_MIN));
            return errors;
        }
        if (password.chars().distinct().count() < PASSWORD_MIN_DISTINCT) {
            errors.add(FieldError.of(field, "account.password.repetitive"));
            return errors;
        }
        String local = emailLocalPart(email);
        if (local != null && local.length() >= EMAIL_PART_MIN
                && password.toLowerCase(Locale.ROOT).contains(local)) {
            errors.add(FieldError.of(field, "account.password.containsEmail"));
        }
        return errors;
    }

    private static String emailLocalPart(String email) {
        if (email == null) {
            return null;
        }
        int at = email.indexOf('@');
        return at <= 0 ? null : email.substring(0, at).toLowerCase(Locale.ROOT);
    }
}
