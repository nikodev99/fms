package org.gu.fms.domain.opening;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;

import java.util.ArrayList;
import java.util.List;

/** Règles d'une reprise d'ouverture. */
public final class OpeningRules {

    public static final int LABEL_MAX = 200;

    private OpeningRules() {
    }

    public static List<FieldError> validate(OpeningEntry e) {
        List<FieldError> errors = new ArrayList<>();
        TextRules.required(errors, "kind", e.kind());
        if (e.kind() != null) {
            if (e.kind().forDriver()) {
                TextRules.required(errors, "driverId", e.driverId());
            } else {
                TextRules.required(errors, "vehicleId", e.vehicleId());
            }
        }
        if (e.amount() == null) {
            errors.add(FieldError.of("amount", "validation.required"));
        } else {
            TextRules.positive(errors, "amount", e.amount());
        }
        TextRules.requireText(errors, "label", TextRules.normalize(e.label()), LABEL_MAX);
        return errors;
    }
}
