package org.gu.fms.domain.report;

import org.gu.fms.domain.finance.FinancialTransaction;
import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.domain.finance.TransactionNature;

import java.util.Map;

/**
 * Somme signée de transactions de même catégorie, nature, sens et véhicule (entrée + , sortie −), telle que la base la
 * calcule par regroupement : les rapports agrègent ces totaux au lieu de relire chaque transaction. Une
 * contre-passation (sens opposé, même catégorie) s'y annule avec son origine.
 *
 * @param vehicleId null pour les transactions sans véhicule
 */
public record TransactionTotal(Long categoryId, TransactionNature nature, TransactionDirection direction,
                               Long vehicleId, long signedMinor) {

    public static TransactionTotal of(FinancialTransaction t) {
        return new TransactionTotal(t.categoryId(), t.nature(), t.direction(), t.vehicleId(), t.signedMinor());
    }

    /** Sens de la catégorie (à défaut, celui des transactions). */
    public TransactionDirection categoryDirection(Map<Long, TransactionDirection> ways) {
        return ways.getOrDefault(categoryId, direction);
    }

    /** Montant du côté de sa catégorie : + ce qui est entré par une catégorie d'entrée, + ce qui est sorti par une de sortie. */
    public long categoryAmount(Map<Long, TransactionDirection> ways) {
        return categoryDirection(ways) == TransactionDirection.INFLOW ? signedMinor : -signedMinor;
    }
}
