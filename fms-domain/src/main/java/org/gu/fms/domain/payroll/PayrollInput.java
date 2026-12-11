package org.gu.fms.domain.payroll;

import org.gu.fms.domain.collection.DriverBalance;
import org.gu.fms.domain.driver.Driver;
import org.gu.fms.domain.money.Money;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * Données d'un calcul de paie mensuel.
 *
 * @param payee           le chauffeur ou l'employé payé
 * @param collectionsBase versements reçus du chauffeur sur le mois (versements − avoirs) : base de la commission ;
 *                        zéro pour un employé
 * @param balance         compte du chauffeur (avances, manquants, autres dettes) ; null pour un employé : aucune retenue
 * @param adjustment      ajustement du brut (prime +, absence −), avec motif sur le bulletin
 * @param contributions   toutes les lignes de cotisations (le calcul retient celles en vigueur au 1er du mois).
 * @param itsBands        toutes les tranches du barème ITS (le calcul retient le barème en vigueur au 1er du mois).
 * @param requested       retenues demandées par l'utilisateur ; null = retenues proposées
 * @param activityStart   date de démarrage de l'activité dans FMS : le mois qui la contient est payé, le fixe au
 *                        prorata des jours à partir de cette date (ou de l'embauche si elle est postérieure) ; null =
 *                        mois complet
 */
public record PayrollInput(
        YearMonth period,
        Payee payee,
        Money collectionsBase,
        Money adjustment,
        List<PayrollContribution> contributions,
        ItsSettings its,
        List<ItsBand> itsBands,
        DriverBalance balance,
        RecoveryPolicy policy,
        Recoveries requested,
        LocalDate activityStart) {

    /** Calcul sans date de démarrage (mois complet). */
    public PayrollInput(YearMonth period, Payee payee, Money collectionsBase, Money adjustment,
                        List<PayrollContribution> contributions, ItsSettings its, List<ItsBand> itsBands,
                        DriverBalance balance, RecoveryPolicy policy, Recoveries requested) {
        this(period, payee, collectionsBase, adjustment, contributions, its, itsBands, balance, policy, requested,
                null);
    }
}
