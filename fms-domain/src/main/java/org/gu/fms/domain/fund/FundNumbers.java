package org.gu.fms.domain.fund;

import java.util.Collection;
import java.util.regex.Pattern;

/**
 * Numéro à 5 chiffres d'un GL (ADR SaaS-011), inspiré du plan de comptes SYSCOHADA révisé : les trois premiers chiffres
 * reprennent le compte de la nature du GL, les deux derniers numérotent les GL de même nature. C'est un repère de
 * gestion, pas une écriture comptable : la correspondance avec les comptes de l'export comptable reste à part.
 *
 * <ul>
 *   <li>10400 — Propriétaire : compte 104 « Compte de l'exploitant » ;</li>
 *   <li>42200 — Salaires : compte 422 « Personnel, rémunérations dues » ;</li>
 *   <li>44000 — Taxes : classe 44 « État et collectivités publiques » (l'enveloppe réunit aussi la CNSS, compte 431) ;</li>
 *   <li>16200 — Emprunts, tous les emprunts (ADR SaaS-012) : compte 162 « Emprunts et dettes auprès des
 *       établissements de crédit » ;</li>
 *   <li>198xx — une provision : compte 198 « Autres provisions pour risques et charges ».</li>
 * </ul>
 */
public final class FundNumbers {

    public static final String OWNER = "10400";
    public static final String PAYROLL = "42200";
    public static final String TAX = "44000";
    public static final String LOANS = "16200";
    public static final String PROVISION_PREFIX = "198";

    private static final Pattern FORMAT = Pattern.compile("\\d{5}");

    private FundNumbers() {
    }

    public static boolean valid(String number) {
        return number != null && FORMAT.matcher(number).matches();
    }

    /**
     * Numéro d'un nouveau GL de cette nature : fixe pour Salaires, Taxes et Emprunts, sinon le premier libre de 01 à 99
     * après le préfixe.
     *
     * @throws IllegalStateException si les 99 numéros de la nature sont pris
     */
    public static String next(FundKind kind, Collection<String> taken) {
        return switch (kind) {
            case PAYROLL -> PAYROLL;
            case TAX -> TAX;
            case LOAN -> LOANS;
            case PROVISION -> free(PROVISION_PREFIX, taken);
        };
    }

    private static String free(String prefix, Collection<String> taken) {
        for (int i = 1; i <= 99; i++) {
            String candidate = prefix + (i < 10 ? "0" : "") + i;
            if (!taken.contains(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("No GL number left after " + prefix);
    }
}
