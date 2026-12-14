package org.gu.fms.domain.payroll;

import org.gu.fms.domain.common.Percent;
import org.gu.fms.domain.driver.MaritalStatus;
import org.gu.fms.domain.employee.Employee;
import org.gu.fms.domain.employee.EmployeeRules;
import org.gu.fms.domain.employee.EmployeeStatus;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class EmployeePayrollTest {

    private static final CurrencyUnit XAF = CurrencyUnit.XAF;
    private static final YearMonth NOV = YearMonth.of(2026, 11);
    private static final ItsSettings ITS_ON = new ItsSettings(true, Percent.of("20"), xaf(1_200), "LF 2026");

    private static Money xaf(long v) {
        return Money.of(v, XAF);
    }

    public static Employee employee(long salary, boolean cnss, boolean its, LocalDate hire) {
        return new Employee(1L, 0, "NGOUABI", "Claire", "Gérante", null, 7L, hire, null, EmployeeStatus.ACTIVE,
                xaf(salary), cnss, null, its, MaritalStatus.SINGLE, 0, null);
    }

    private static PayrollResult calc(Employee e, LocalDate start) {
        return PayrollCalculator.calculate(new PayrollInput(NOV, e, xaf(0), xaf(0), PayrollCalculatorTest.cnss(), ITS_ON,
                ItsScaleTest.lf2026(), null, RecoveryPolicy.excelDefault(), null, start));
    }

    @Test
    void anEmployeeIsPaidLikeADriverOnAFixedSalary() {
        // same figures as the driver on a fixed 400 000 (PayrollCalculatorTest): same contributions, same ITS
        PayrollResult r = calc(employee(400_000, true, true, LocalDate.of(2025, 1, 6)), null);
        assertEquals(xaf(400_000), r.gross());
        assertEquals(xaf(16_000), r.employeeContributions());
        assertEquals(xaf(35_575), r.its());
        assertEquals(xaf(348_425), r.netPayable());
        assertEquals(xaf(481_120), r.employerCost());
        assertEquals(xaf(0), r.commission());
        assertTrue(r.recoveries().total().isZero(), "no driver account: nothing recovered");
    }

    @Test
    void withoutCnssNorItsTheNetIsTheGross() {
        PayrollResult r = calc(employee(250_000, false, false, LocalDate.of(2025, 1, 6)), null);
        assertEquals(xaf(250_000), r.netPayable());
        assertEquals(xaf(0), r.employerCharges());
    }

    @Test
    void theFirstMonthIsProrated() {
        // hired on 20 November: 11 days of 30
        PayrollResult r = calc(employee(300_000, false, false, LocalDate.of(2026, 11, 20)), LocalDate.of(2026, 11, 8));
        assertEquals(xaf(110_000), r.gross());
    }

    @Test
    void payableWhileActiveOrUntilTheMonthOfItsEnd() {
        Employee active = employee(300_000, false, false, LocalDate.of(2026, 11, 20));
        assertTrue(active.payableIn(NOV));
        assertFalse(active.payableIn(YearMonth.of(2026, 10)), "not hired yet");
        Employee gone = new Employee(1L, 0, "A", null, "Gardien", null, null, LocalDate.of(2025, 1, 1),
                LocalDate.of(2026, 11, 15), EmployeeStatus.INACTIVE, xaf(100_000), false, null, false, null, null, null);
        assertTrue(gone.payableIn(NOV), "paid for the month he left");
        assertFalse(gone.payableIn(YearMonth.of(2026, 12)));
    }

    @Test
    void rulesRequireAJobAndAPositiveSalary() {
        Employee bad = new Employee(null, 0, " ngouabi ", null, " ", null, null, LocalDate.of(2027, 1, 1),
                LocalDate.of(2026, 1, 1), EmployeeStatus.ACTIVE, xaf(0), false, null, false, null, -1, null);
        List<String> keys = EmployeeRules.validate(EmployeeRules.normalize(bad), LocalDate.of(2026, 12, 10)).stream()
                .map(f -> f.field() + ":" + f.messageKey()).toList();
        assertTrue(keys.contains("jobTitle:validation.required"), keys.toString());
        assertTrue(keys.contains("monthlySalary:validation.positive"), keys.toString());
        assertTrue(keys.contains("hireDate:validation.notInFuture"), keys.toString());
        assertTrue(keys.contains("endDate:employee.endBeforeHire"), keys.toString());
        assertTrue(keys.contains("dependentChildren:validation.range"), keys.toString());
        assertEquals("NGOUABI", EmployeeRules.normalize(bad).lastName());
    }
}
