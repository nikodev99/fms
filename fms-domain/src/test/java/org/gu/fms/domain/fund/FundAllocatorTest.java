package org.gu.fms.domain.fund;

import org.gu.fms.domain.allocation.AllocationBasis;
import org.gu.fms.domain.allocation.AllocationPurpose;
import org.gu.fms.domain.allocation.AllocationRule;
import org.gu.fms.domain.common.Percent;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.domain.payroll.EmployeePayrollTest;
import org.gu.fms.domain.payroll.PayrollCalculator;
import org.gu.fms.domain.payroll.PayrollCalculatorTest;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Répartition « à la pointe » (ADR SaaS-010, SaaS-012) : chaque commission et ses charges sur le seul versement de son
 * chauffeur, un emprunt de véhicule sur les seuls versements de ce véhicule (tous les emprunts dans un seul GL, chacun
 * avec son dû), jamais plus que le reçu, le manque reporté. Montants attendus calculés à la main.
 */
class FundAllocatorTest {

    private static final CurrencyUnit XAF = CurrencyUnit.XAF;
    private static final long PAYROLL = 100;
    private static final long TAX = 101;
    private static final long LOAN_FUND = 160;
    /** Emprunts (identifiants d'emprunt, pas d'enveloppe) : l'un lié au véhicule 1, l'autre sans véhicule. */
    private static final long LOAN_V1 = 200;
    private static final long LOAN_GLOBAL = 201;
    private static final long FIXED_PROVISION = 301;
    private static final long PERCENT_PROVISION = 302;

    private static Money xaf(long v) {
        return Money.of(v, XAF);
    }

    private static AllocationRule rule(AllocationBasis basis, String rate, Long amount) {
        return new AllocationRule(1L, 0, "r", AllocationPurpose.MAINTENANCE, basis, rate == null ? null : Percent.of(rate),
                amount == null ? null : xaf(amount), true, "m");
    }

    private static FundAllocator.Collection collection(long driver, long vehicle, long received, String commission) {
        return new FundAllocator.Collection(driver, vehicle, xaf(received),
                commission == null ? null : Percent.of(commission), commission == null ? null : Percent.of("10"));
    }

    private static List<FundAllocator.LoanTarget> loans() {
        return List.of(new FundAllocator.LoanTarget(LOAN_V1, Set.of(1L)),
                new FundAllocator.LoanTarget(LOAN_GLOBAL, Set.of()));
    }

    private static List<FundAllocator.ProvisionTarget> provisions() {
        return List.of(new FundAllocator.ProvisionTarget(FIXED_PROVISION, rule(AllocationBasis.FIXED_MONTHLY, null, 15_500L)),
                new FundAllocator.ProvisionTarget(PERCENT_PROVISION, rule(AllocationBasis.COLLECTIONS_PERCENT, "10", null)));
    }

    private static Map<Long, Money> backlog() {
        Map<Long, Money> b = new HashMap<>();
        b.put(PAYROLL, xaf(3_226));
        b.put(TAX, xaf(1_000));
        b.put(FIXED_PROVISION, xaf(500));
        return b;
    }

    private static Map<Long, Money> loanBacklog() {
        return Map.of(LOAN_V1, xaf(2_500), LOAN_GLOBAL, xaf(1_000));
    }

    private static FundAllocator.Result allocate(List<FundAllocator.Collection> collections, Map<Long, Money> backlog) {
        return allocate(collections, backlog, loanBacklog());
    }

    private static FundAllocator.Result allocate(List<FundAllocator.Collection> collections, Map<Long, Money> backlog,
                                                 Map<Long, Money> loanBacklog) {
        return FundAllocator.allocate(new FundAllocator.Input(collections, PAYROLL, TAX, LOAN_FUND, loans(),
                provisions(), backlog, loanBacklog, XAF));
    }

    private static long funded(FundAllocator.Result r, long fund) {
        return r.fundedTo(fund).minor();
    }

    private static long toLoan(FundAllocator.Result r, long loan) {
        return r.fundedToLoan(loan).minor();
    }

    @Test
    void eachCommissionIsPaidByItsOwnCollectionThenTheCommonPotPaysWhatIsDue() {
        // A (véhicule 1) 20 000 à 25 % ; B (véhicule 2) 18 000 au fixe ; C (véhicule 3) 16 000 à 25 %
        FundAllocator.Result r = allocate(List.of(collection(1, 1, 20_000, "25"), collection(2, 2, 18_000, null),
                collection(3, 3, 16_000, "25")), backlog());

        // commissions : 5 000 + 4 000, chacune sur son versement ; puis le dû fixe du jour 3 226
        assertEquals(5_000 + 4_000 + 3_226, funded(r, PAYROLL));
        // charges des commissions : 10 % × 5 000 + 10 % × 4 000 ; puis le dû 1 000
        assertEquals(500 + 400 + 1_000, funded(r, TAX));
        assertEquals(2_500, toLoan(r, LOAN_V1), "sur le pot du véhicule 1 (14 500)");
        assertEquals(1_000, toLoan(r, LOAN_GLOBAL));
        assertEquals(3_500, funded(r, LOAN_FUND), "un seul GL Emprunts");
        assertEquals(500, funded(r, FIXED_PROVISION));
        assertEquals(5_400, funded(r, PERCENT_PROVISION), "10 % de 54 000");
        assertEquals(54_000, r.collections().minor());
        assertEquals(54_000 - 23_526, r.toOwner().minor());
        assertTrue(r.backlogAfter().isEmpty(), "tout ce qui était dû est payé");

        FundAllocator.CollectionSplit a = r.splits().get(0);
        assertEquals(5_000, a.payroll().minor());
        assertEquals(500, a.tax().minor());
        assertEquals(14_500, a.vehiclePot().minor());
    }

    @Test
    void nothingReceivedNothingShared() {
        FundAllocator.Result r = allocate(List.of(collection(1, 1, 0, "25")), backlog());
        assertTrue(r.fundings().isEmpty());
        assertEquals(0, r.toOwner().minor());
        assertEquals(3_226, r.backlogAfter().get(PAYROLL).minor(), "le dû reste à constituer");
    }

    @Test
    void neverMoreThanReceivedTheRestIsCarriedInPriorityOrder() {
        // B paie 2 000 : les Salaires d'abord, le reste reporté
        FundAllocator.Result r = allocate(List.of(collection(2, 2, 2_000, null)), backlog());
        assertEquals(2_000, funded(r, PAYROLL));
        assertEquals(0, funded(r, TAX));
        assertEquals(0, r.toOwner().minor());
        assertEquals(1_226, r.backlogAfter().get(PAYROLL).minor());
        assertEquals(1_000, r.backlogAfter().get(TAX).minor());
        assertEquals(200, r.backlogAfter().get(PERCENT_PROVISION).minor(), "10 % de 2 000, reporté");
    }

    @Test
    void aVehicleLoanIsNeverPaidByAnotherVehicle() {
        FundAllocator.Result r = allocate(List.of(collection(2, 2, 50_000, null)), backlog());
        assertEquals(0, toLoan(r, LOAN_V1));
        assertEquals(2_500, r.loanBacklogAfter().get(LOAN_V1).minor());
        assertEquals(2_500, r.backlogAfter().get(LOAN_FUND).minor(), "le GL Emprunts porte le reste de ses emprunts");
        assertEquals(1_000, toLoan(r, LOAN_GLOBAL));
    }

    @Test
    void aCreditNoteLargerThanTheCollectionsCountsForZero() {
        FundAllocator.Result r = allocate(List.of(collection(1, 1, -5_000, "25")), Map.of());
        assertTrue(r.fundings().isEmpty());
        assertTrue(r.dues().isEmpty());
        assertEquals(0, r.collections().minor());
    }

    @Test
    void fixedDuesOfADayAddUpToTheExactMonthlyAndYearlyAmounts() {
        var payee = new FundAllocator.FixedPayee(null, 7L, "Claire", xaf(310_000), xaf(31_000));
        var taxes = List.of(new CompanyTax(1L, 0, "Patente", xaf(365_000), TaxPeriodicity.YEARLY, true, null),
                new CompanyTax(2L, 0, "Stationnement", xaf(90_000), TaxPeriodicity.QUARTERLY, true, null),
                new CompanyTax(3L, 0, "Arrêtée", xaf(1_000), TaxPeriodicity.MONTHLY, false, null));
        Map<Long, Long> month = new HashMap<>();
        for (int d = 1; d <= 31; d++) {
            var dues = FundAllocator.fixedDues(new FundAllocator.FixedInput(LocalDate.of(2026, 1, d), PAYROLL, TAX,
                    LOAN_FUND, List.of(payee), taxes, List.of(new FundAllocator.LoanDue(LOAN_V1, xaf(250_000))),
                    provisions(), 4, XAF));
            for (var due : dues) {
                month.merge(due.fundId(), due.amount().minor(), Long::sum);
            }
            if (d == 1) {
                assertEquals(10_000, dues.stream().filter(x -> x.basis().equals(FundAllocator.BASIS_FIXED_SALARY))
                        .mapToLong(x -> x.amount().minor()).sum());
                assertEquals(1_000 + 1_000 + 1_000, dues.stream().filter(x -> x.fundId() == TAX)
                        .mapToLong(x -> x.amount().minor()).sum(), "charges 1 000 + patente 1 000 + stationnement 1 000");
            }
        }
        assertEquals(310_000, month.get(PAYROLL));
        assertEquals(31_000 + 31_000 + 31_000, month.get(TAX), "31 jours de patente (365 j) et de stationnement (90 j)");
        assertEquals(250_000, month.get(LOAN_FUND), "échéances du mois, part du jour");
        assertEquals(15_500, month.get(FIXED_PROVISION));
        assertEquals(null, month.get(PERCENT_PROVISION), "les % ne sont dus que sur des versements");

        long year = 0;
        for (LocalDate d = LocalDate.of(2026, 1, 1); d.getYear() == 2026; d = d.plusDays(1)) {
            year += FundAllocator.periodShare(xaf(365_001), TaxPeriodicity.YEARLY, d).minor();
        }
        assertEquals(365_001, year);
    }

    @Test
    void theRegularisationComparesTheMonthsDuesWithThePayslip() {
        // bulletin : brut 400 000, retenues 51 575, manquant récupéré 10 000, charges patronales 81 120
        var r = FundAllocator.regularise(PAYROLL, TAX, xaf(395_000), xaf(80_000), xaf(400_000), xaf(51_575),
                xaf(10_000), xaf(81_120));
        assertEquals(390_000, r.get(0).actual().minor(), "le manquant récupéré est au propriétaire");
        assertEquals(-5_000, r.get(0).gap().minor(), "trop reçu : rendu");
        assertEquals(1_120, r.get(1).gap().minor(), "encore dû aux Taxes");
    }

    @Test
    void employerChargesFollowThePayslipRules() {
        var claire = EmployeePayrollTest.employee(400_000, true, true, LocalDate.of(2026, 1, 1));
        var day = LocalDate.of(2026, 12, 1);
        assertEquals(81_120, PayrollCalculator.employerCharges(PayrollCalculatorTest.cnss(), claire, day, xaf(400_000))
                .minor(), "8 % + 10,03 % + 2,25 % (TUS désactivée)");
        assertEquals("20.28", PayrollCalculator.employerRate(PayrollCalculatorTest.cnss(), claire, day).value()
                .stripTrailingZeros().toPlainString());
        var undeclared = EmployeePayrollTest.employee(400_000, false, true, LocalDate.of(2026, 1, 1));
        assertEquals(0, PayrollCalculator.employerCharges(PayrollCalculatorTest.cnss(), undeclared, day, xaf(400_000))
                .minor());
    }

    /**
     * Une journée réaliste : 2 taxis, un chauffeur à 25 % (véhicule 1, emprunt lié de 6 643 par jour), un au fixe
     * (véhicule 2) ; Salaires dû 9 677 (fixe du jour), Taxes 1 645, une provision de 10 % des versements.
     */
    @Test
    void aRealDayEveryEnvelopeGetsItsShareAndTheOwnerTheRest() {
        Map<Long, Money> backlog = new HashMap<>();
        backlog.put(PAYROLL, xaf(9_677));
        backlog.put(TAX, xaf(1_645));
        FundAllocator.Result r = FundAllocator.allocate(new FundAllocator.Input(
                List.of(collection(1, 1, 30_000, "25"), collection(2, 2, 25_000, null)), PAYROLL, TAX, LOAN_FUND,
                List.of(new FundAllocator.LoanTarget(LOAN_V1, Set.of(1L))),
                List.of(new FundAllocator.ProvisionTarget(PERCENT_PROVISION,
                        rule(AllocationBasis.COLLECTIONS_PERCENT, "10", null))),
                backlog, Map.of(LOAN_V1, xaf(6_643)), XAF));
        // commission 7 500 sur les 30 000 du chauffeur 1, ses charges 750 ; puis le fixe du jour 9 677
        assertEquals(7_500 + 9_677, funded(r, PAYROLL));
        assertEquals(750 + 1_645, funded(r, TAX));
        // l'emprunt du véhicule 1 sur le reste de son versement (30 000 − 8 250 = 21 750)
        assertEquals(6_643, toLoan(r, LOAN_V1));
        assertEquals(6_643, funded(r, LOAN_FUND));
        assertEquals(5_500, funded(r, PERCENT_PROVISION), "10 % de 55 000");
        assertEquals(55_000 - 17_177 - 2_395 - 6_643 - 5_500, r.toOwner().minor());
        assertTrue(r.backlogAfter().isEmpty());
        assertTrue(r.loanBacklogAfter().isEmpty());
    }

    /**
     * Provision d'un seul véhicule (Premium, ADR SaaS-013) : 10 % des versements du véhicule 2 seulement, payée par son
     * seul versement ; le véhicule 1 n'y contribue jamais, même quand le véhicule 2 ne verse rien.
     */
    @Test
    void aVehicleProvisionIsOwedAndPaidByThatVehicleOnly() {
        FundAllocator.ProvisionTarget tyres = new FundAllocator.ProvisionTarget(PERCENT_PROVISION,
                rule(AllocationBasis.COLLECTIONS_PERCENT, "10", null), 2L);
        FundAllocator.Result r = FundAllocator.allocate(new FundAllocator.Input(
                List.of(collection(1, 1, 30_000, null), collection(2, 2, 25_000, null)), PAYROLL, TAX, LOAN_FUND,
                List.of(), List.of(tyres), new HashMap<>(), Map.of(), XAF));
        assertEquals(2_500, funded(r, PERCENT_PROVISION), "10 % des 25 000 du véhicule 2");
        assertEquals(55_000 - 2_500, r.toOwner().minor());

        // le véhicule 2 ne verse rien : rien n'est dû, et le véhicule 1 ne paie pas pour lui ce qui restait dû
        Map<Long, Money> late = new HashMap<>();
        late.put(PERCENT_PROVISION, xaf(1_000));
        FundAllocator.Result alone = FundAllocator.allocate(new FundAllocator.Input(
                List.of(collection(1, 1, 30_000, null)), PAYROLL, TAX, LOAN_FUND, List.of(), List.of(tyres), late,
                Map.of(), XAF));
        assertEquals(0, funded(alone, PERCENT_PROVISION));
        assertEquals(1_000, alone.backlogAfter().get(PERCENT_PROVISION).minor(), "reste dû, sur le véhicule 2");
        assertEquals(30_000, alone.toOwner().minor());

        // montant fixe par véhicule : la provision d'un véhicule compte ce seul véhicule (31 jours = le montant)
        FundAllocator.ProvisionTarget insurance = new FundAllocator.ProvisionTarget(FIXED_PROVISION,
                rule(AllocationBasis.FIXED_MONTHLY_PER_VEHICLE, null, 31_000L), 2L);
        long month = 0;
        for (int d = 1; d <= 31; d++) {
            for (FundAllocator.Due due : FundAllocator.fixedDues(new FundAllocator.FixedInput(LocalDate.of(2026, 1, d),
                    PAYROLL, TAX, null, List.of(), List.of(), List.of(), List.of(insurance), 4, XAF))) {
                month += due.amount().minor();
            }
        }
        assertEquals(31_000, month, "31 000 pour ce véhicule, pas × 4 véhicules en service");
    }
}
