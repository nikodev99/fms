package org.gu.fms.domain.driver;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.money.Money;

import java.util.ArrayList;
import java.util.List;

/**
 * Caution d'un chauffeur : somme des mouvements. Elle ne devient jamais négative : on ne restitue ni n'impute plus
 * que ce qui est détenu, et une imputation ne dépasse pas la dette visée.
 */
public final class DepositRules {

    private DepositRules() {
    }

    /** Restitution ou imputation de {@code amount} sur une caution détenue {@code held}. */
    public static List<FieldError> checkWithdrawal(Money amount, Money held) {
        List<FieldError> errors = new ArrayList<>();
        if (amount == null) {
            errors.add(FieldError.of("amount", "validation.required"));
        } else if (!amount.isPositive()) {
            errors.add(FieldError.of("amount", "validation.positive"));
        } else if (amount.compareTo(held) > 0) {
            errors.add(FieldError.of("amount", "deposit.aboveHeld"));
        }
        return errors;
    }

    /** Imputation : plafonnée aussi par la dette de la rubrique visée. */
    public static List<FieldError> checkApplication(Money amount, Money held, Money debt) {
        List<FieldError> errors = checkWithdrawal(amount, held);
        if (errors.isEmpty() && amount.compareTo(debt) > 0) {
            errors.add(FieldError.of("amount", "deposit.aboveDebt"));
        }
        return errors;
    }
}
