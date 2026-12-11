package org.gu.fms.domain.payroll;

import org.gu.fms.domain.common.Percent;
import org.gu.fms.domain.driver.MaritalStatus;
import org.gu.fms.domain.driver.PayScheme;
import org.gu.fms.domain.money.Money;

import java.time.LocalDate;

/**
 * Ce que le calcul de paie lit d'un salarié : un chauffeur ({@code Driver}) ou un autre employé
 * ({@code Employee} : fixe mensuel seulement). Mêmes cotisations, même ITS.
 */
public interface Payee {

    PayScheme payScheme();

    /** Fixe mensuel (mois complet), null sans partie fixe. */
    Money fixedSalary();

    /** Taux de commission sur les versements, null sans commission. */
    Percent commissionRate();

    LocalDate hireDate();

    boolean cnssSubject();

    boolean itsSubject();

    MaritalStatus maritalStatus();

    Integer dependentChildren();

    /** « MBEMBA Jean ». */
    String displayName();
}
