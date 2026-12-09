package org.gu.fms.domain.finance;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.money.Money;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Comptage des billets et pièces à la clôture d'un compte de caisse (décision du 09/12/2026).
 * <ul>
 *   <li>Gammes par devise, vérifiées à la source : XAF (BEAC) billets 10 000, 5 000, 2 000, 1 000, 500 ; pièces
 *       « Type 2024 » (avril 2025, avec les anciennes) 500, 200, 100, 50, 25, 10, 5, 2, 1. Une autre devise n'a pas
 *       de comptage tant que sa gamme n'est pas ajoutée ici.</li>
 *   <li>Le comptage est facultatif, mais une clôture sans comptage ne peut pas suivre une autre clôture sans
 *       comptage du même compte.</li>
 *   <li>Avec un comptage, le solde réel est le total compté.</li>
 * </ul>
 */
public final class CashCountRules {

    private static final Map<String, List<CashDenomination>> RANGES = Map.of(
            "XAF", range(new long[] {10_000, 5_000, 2_000, 1_000, 500}, new long[] {500, 200, 100, 50, 25, 10, 5, 2, 1}));

    private CashCountRules() {
    }

    private static List<CashDenomination> range(long[] notes, long[] coins) {
        List<CashDenomination> list = new ArrayList<>();
        for (long n : notes) {
            list.add(new CashDenomination(CashDenomination.Kind.NOTE, n));
        }
        for (long c : coins) {
            list.add(new CashDenomination(CashDenomination.Kind.COIN, c));
        }
        return List.copyOf(list);
    }

    /** Billets puis pièces de la devise, du plus grand au plus petit ; vide si la gamme n'est pas connue. */
    public static List<CashDenomination> denominations(String currencyCode) {
        return RANGES.getOrDefault(currencyCode, List.of());
    }

    public static long total(List<CashCountLine> lines) {
        return lines.stream().mapToLong(CashCountLine::amount).sum();
    }

    /**
     * @param lines            comptage saisi (vide = sans comptage)
     * @param countable        compte de caisse dont la devise a une gamme connue
     * @param previousUncounted la clôture précédente en vigueur du compte n'avait pas de comptage
     * @param actual           solde réel saisi
     */
    public static List<FieldError> validate(List<CashCountLine> lines, boolean countable, boolean previousUncounted,
                                            String currencyCode, Money actual) {
        List<FieldError> errors = new ArrayList<>();
        boolean counted = lines.stream().anyMatch(l -> l.quantity() > 0);
        if (!countable) {
            if (counted) {
                errors.add(FieldError.of("count", "closing.count.notCash"));
            }
            return errors;
        }
        if (!counted) {
            if (previousUncounted) {
                errors.add(FieldError.of("count", "closing.count.required"));
            }
            return errors;
        }
        Set<CashDenomination> allowed = new HashSet<>(denominations(currencyCode));
        Set<CashDenomination> seen = new HashSet<>();
        for (CashCountLine l : lines) {
            CashDenomination d = new CashDenomination(l.kind(), l.value());
            if (!allowed.contains(d) || !seen.add(d)) {
                errors.add(FieldError.of("count", "closing.count.unknownDenomination", l.value()));
                return errors;
            }
            if (l.quantity() < 0 || l.quantity() > 1_000_000) {
                errors.add(FieldError.of("count", "closing.count.quantityInvalid"));
                return errors;
            }
        }
        if (actual == null || total(lines) != actual.minor()) {
            errors.add(FieldError.of("actual", "closing.count.mismatch"));
        }
        return errors;
    }
}
