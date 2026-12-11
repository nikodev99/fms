package org.gu.fms.domain.report;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Vrai bénéfice d'un véhicule sur une période (ADR SaaS-009, Standard) : recettes d'exploitation enregistrées sur lui −
 * charges d'exploitation − réparations − part des salaires de ses chauffeurs − charges financières de son emprunt.
 * Le capital remboursé est une sortie de trésorerie, pas une charge : il est montré à part, comme le cash dégagé.
 * <ul>
 *   <li>Part des salaires : le coût employeur des bulletins validés ou payés d'un chauffeur, réparti entre les
 *       véhicules au prorata de ses versements sur chacun (un chauffeur de relève ou de nuit paie sa part au véhicule
 *       qu'il a conduit).</li>
 *   <li>Retour sur investissement : bénéfice cumulé depuis le démarrage ÷ prix d'achat.</li>
 * </ul>
 */
public final class VehicleProfitability {

    private VehicleProfitability() {
    }

    /**
     * Montants de la période pour un véhicule (unités mineures, positifs).
     *
     * @param principalRepaid capital d'emprunt remboursé (trésorerie, hors résultat)
     * @param lifetimeProfit  bénéfice depuis le démarrage (même méthode), pour le retour sur investissement
     * @param purchasePrice   prix d'achat, null s'il n'est pas connu
     */
    public record Input(long vehicleId, String registration, long revenue, long operatingCosts, long repairs,
                        long salaries, long financialCharges, long principalRepaid, long lifetimeProfit,
                        Long purchasePrice) {
    }

    /**
     * @param profit    recettes − charges − réparations − salaires − charges financières
     * @param cash      bénéfice − capital remboursé : ce que le véhicule a réellement laissé en trésorerie
     * @param marginBp  bénéfice ÷ recettes, null sans recettes
     * @param paybackBp bénéfice cumulé ÷ prix d'achat, null sans prix
     */
    public record Row(long vehicleId, String registration, long revenue, long operatingCosts, long repairs,
                      long salaries, long financialCharges, long profit, long principalRepaid, long cash,
                      Long marginBp, long lifetimeProfit, Long purchasePrice, Long paybackBp) {
    }

    public static Row of(Input in) {
        long profit = in.revenue() - in.operatingCosts() - in.repairs() - in.salaries() - in.financialCharges();
        Long margin = in.revenue() == 0 ? null : ratioBp(profit, in.revenue());
        Long payback = in.purchasePrice() == null || in.purchasePrice() <= 0 ? null
                : ratioBp(in.lifetimeProfit(), in.purchasePrice());
        return new Row(in.vehicleId(), in.registration(), in.revenue(), in.operatingCosts(), in.repairs(),
                in.salaries(), in.financialCharges(), profit, in.principalRepaid(), profit - in.principalRepaid(),
                margin, in.lifetimeProfit(), in.purchasePrice(), payback);
    }

    /**
     * Répartit le coût de chaque chauffeur entre les véhicules au prorata de ses versements sur chacun (plus grand
     * reste : la somme des parts est exactement le coût). Un chauffeur sans versement positif n'est réparti sur aucun
     * véhicule (son coût reste « non réparti »).
     *
     * @param costByDriver        coût employeur par chauffeur
     * @param collectionsByDriver versements par chauffeur puis par véhicule
     * @return part des salaires par véhicule
     */
    public static Map<Long, Long> salaryShares(Map<Long, Long> costByDriver,
                                               Map<Long, Map<Long, Long>> collectionsByDriver) {
        Map<Long, Long> result = new LinkedHashMap<>();
        for (Map.Entry<Long, Long> e : costByDriver.entrySet()) {
            long cost = e.getValue();
            Map<Long, Long> byVehicle = collectionsByDriver.getOrDefault(e.getKey(), Map.of());
            long total = byVehicle.values().stream().filter(v -> v > 0).mapToLong(Long::longValue).sum();
            if (cost == 0 || total <= 0) {
                continue;
            }
            List<long[]> parts = new ArrayList<>();          // [vehicle, share, remainder numerator]
            long given = 0;
            for (Map.Entry<Long, Long> v : byVehicle.entrySet()) {
                if (v.getValue() <= 0) {
                    continue;
                }
                long numerator = Math.multiplyExact(cost, v.getValue());
                long share = numerator / total;
                parts.add(new long[] {v.getKey(), share, numerator % total});
                given += share;
            }
            parts.sort((a, b) -> Long.compare(b[2], a[2]));
            for (int i = 0; given < cost && i < parts.size(); i++, given++) {
                parts.get(i)[1]++;
            }
            for (long[] p : parts) {
                result.merge(p[0], p[1], Long::sum);
            }
        }
        return result;
    }

    static long ratioBp(long value, long base) {
        return BigDecimal.valueOf(value).multiply(BigDecimal.valueOf(10_000))
                .divide(BigDecimal.valueOf(base), 0, RoundingMode.HALF_UP).longValueExact();
    }
}
