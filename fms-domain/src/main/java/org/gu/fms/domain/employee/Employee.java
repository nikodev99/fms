package org.gu.fms.domain.employee;

import org.gu.fms.domain.common.Percent;
import org.gu.fms.domain.driver.MaritalStatus;
import org.gu.fms.domain.driver.PayScheme;
import org.gu.fms.domain.money.Money;
import org.gu.fms.domain.payroll.Payee;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Salarié autre qu'un chauffeur (gérant, caissier, mécanicien, gardien… et le propriétaire lui-même s'il se verse un
 * salaire), payé d'un fixe mensuel. Mêmes cotisations et même ITS qu'un chauffeur ; pas de commission, pas de compte
 * chauffeur (aucune retenue d'avance ou de manquant).
 *
 * @param userId        membre de l'application lié à cette fiche (accès facultatif), null sans accès
 * @param monthlySalary fixe mensuel brut (mois complet) ; le premier mois et le mois d'embauche sont proratisés
 * @param endDate       fin de contrat : plus de bulletin après le mois de cette date
 */
public record Employee(
        Long id,
        long version,
        String lastName,
        String firstName,
        String jobTitle,
        String phone,
        Long userId,
        LocalDate hireDate,
        LocalDate endDate,
        EmployeeStatus status,
        Money monthlySalary,
        boolean cnssSubject,
        String cnssNumber,
        boolean itsSubject,
        MaritalStatus maritalStatus,
        Integer dependentChildren,
        String notes) implements Payee {

    public Employee {
        Objects.requireNonNull(status, "status");
    }

    @Override
    public PayScheme payScheme() {
        return PayScheme.FIXED;
    }

    @Override
    public Money fixedSalary() {
        return monthlySalary;
    }

    @Override
    public Percent commissionRate() {
        return null;
    }

    @Override
    public String displayName() {
        if (lastName == null) {
            return firstName == null ? "" : firstName;
        }
        return firstName == null ? lastName : lastName + " " + firstName;
    }

    /** Mis en paie pour ce mois : actif (ou parti pendant ce mois), embauché au plus tard le dernier jour du mois. */
    public boolean payableIn(java.time.YearMonth period) {
        boolean started = hireDate == null || !hireDate.isAfter(period.atEndOfMonth());
        boolean notGone = endDate == null || !endDate.isBefore(period.atDay(1));
        return started && notGone && (status == EmployeeStatus.ACTIVE || endDate != null);
    }
}
