package org.gu.fms.domain.payroll;

import org.gu.fms.domain.common.FieldError;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Règles d'une tranche du barème ITS, communes au bureau et au SaaS (jusqu'ici dans le service du bureau).
 *
 * Une tranche se contrôle seule ({@link #validate}) puis dans le barème de sa date d'effet ({@link #checkInScale}).
 * La tranche « sans limite » peut manquer pendant la saisie d'un nouveau barème : le barème est alors signalé
 * incomplet ({@link ItsScale#validate}) mais la saisie n'est pas bloquée.
 */
public final class ItsBandRules {

    private ItsBandRules() {
    }

    public static List<FieldError> validate(ItsBand b) {
        List<FieldError> errors = new ArrayList<>();
        if (b.effectiveFrom() == null) {
            errors.add(FieldError.of("effectiveFrom", "validation.required"));
        }
        if ((b.rate() == null) == (b.fixedAmount() == null)) {
            errors.add(FieldError.of("rate", "its.band.rateOrFixed"));
        }
        if (b.upTo() != null && !b.upTo().isPositive()) {
            errors.add(FieldError.of("upTo", "validation.positive"));
        }
        if (b.fixedAmount() != null && b.fixedAmount().isNegative()) {
            errors.add(FieldError.of("fixedAmount", "validation.notNegative"));
        }
        return errors;
    }

    /**
     * Contrôle de {@code band} dans le barème de sa date d'effet.
     *
     * @param sameDate tranches enregistrées à la même date d'effet (la version enregistrée de {@code band}, s'il y en
     *                 a une, est ignorée)
     */
    public static List<FieldError> checkInScale(ItsBand band, List<ItsBand> sameDate) {
        List<FieldError> errors = new ArrayList<>();
        if (band.effectiveFrom() == null) {
            return errors;
        }
        List<ItsBand> scale = new ArrayList<>();
        for (ItsBand other : sameDate) {
            if (Objects.equals(other.id(), band.id())) {
                continue;
            }
            if (Objects.equals(other.upTo(), band.upTo())) {
                errors.add(FieldError.of("upTo", "its.band.duplicate"));
                return errors;
            }
            scale.add(other);
        }
        scale.add(band);
        for (FieldError e : ItsScale.validate(scale)) {
            if (!"its.scale.lastOpen".equals(e.messageKey())) {
                errors.add(e);
            }
        }
        return errors;
    }
}
