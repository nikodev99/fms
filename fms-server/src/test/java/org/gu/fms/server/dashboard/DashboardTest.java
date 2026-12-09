package org.gu.fms.server.dashboard;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.gu.fms.domain.finance.FinancialTransaction;
import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.domain.finance.TransactionNature;
import org.gu.fms.domain.finance.TransactionSource;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.domain.report.OperatingResult;
import org.gu.fms.server.dashboard.api.DashboardView;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Aggregations of the dashboard: a reversal cancels its entry on the side of its category. */
class DashboardFiguresTest {

    private static final CurrencyUnit XAF = CurrencyUnit.XAF;
    private static final long COLLECTIONS = 1;
    private static final long FUEL = 2;
    private static final long LOAN_IN = 3;
    private static final long PRINCIPAL = 4;
    private static final long INTEREST = 5;
    private static final long TRANSFER_OUT = 6;
    private static final long ADVANCE = 7;
    private static final Map<Long, TransactionDirection> WAYS = Map.of(
            COLLECTIONS, TransactionDirection.INFLOW, FUEL, TransactionDirection.OUTFLOW,
            LOAN_IN, TransactionDirection.INFLOW, PRINCIPAL, TransactionDirection.OUTFLOW,
            INTEREST, TransactionDirection.OUTFLOW, TRANSFER_OUT, TransactionDirection.OUTFLOW,
            ADVANCE, TransactionDirection.OUTFLOW);
    private static final Map<Long, String> NAMES = Map.of(COLLECTIONS, "Versements", FUEL, "Carburant");

    private static long ids = 100;

    private static FinancialTransaction tx(long category, TransactionNature nature, TransactionDirection direction,
                                           long amount, Long vehicle) {
        return new FinancialTransaction(ids++, 0, LocalDate.of(2026, 12, 1), null, direction, category, nature, 1L,
                Money.of(amount, XAF), vehicle, null, null, null, TransactionSource.MANUAL, null, null, null, null);
    }

    private final List<FinancialTransaction> txs = List.of(
            tx(COLLECTIONS, TransactionNature.OPERATING, TransactionDirection.INFLOW, 100_000, 10L),
            tx(COLLECTIONS, TransactionNature.OPERATING, TransactionDirection.INFLOW, 50_000, 11L),
            // a collection of 20 000 reversed: entry and reversal cancel out
            tx(COLLECTIONS, TransactionNature.OPERATING, TransactionDirection.INFLOW, 20_000, 10L),
            tx(COLLECTIONS, TransactionNature.OPERATING, TransactionDirection.OUTFLOW, 20_000, 10L),
            tx(FUEL, TransactionNature.OPERATING, TransactionDirection.OUTFLOW, 30_000, 10L),
            tx(FUEL, TransactionNature.OPERATING, TransactionDirection.OUTFLOW, 5_000, null),
            tx(LOAN_IN, TransactionNature.FINANCING, TransactionDirection.INFLOW, 1_000_000, null),
            tx(PRINCIPAL, TransactionNature.FINANCING, TransactionDirection.OUTFLOW, 200_000, null),
            tx(INTEREST, TransactionNature.FINANCIAL_CHARGE, TransactionDirection.OUTFLOW, 12_000, null),
            tx(TRANSFER_OUT, TransactionNature.TRANSFER, TransactionDirection.OUTFLOW, 40_000, null),
            tx(ADVANCE, TransactionNature.DRIVER_ACCOUNT, TransactionDirection.OUTFLOW, 15_000, null));

    @Test
    void cashFlowByNatureLeavesTransfersOut() {
        DashboardView.CashFlow flow = DashboardFigures.cashFlow(txs, WAYS);
        assertEquals(150_000 + 1_000_000, flow.inflows());
        assertEquals(35_000 + 200_000 + 12_000 + 15_000, flow.outflows());
        assertEquals(flow.inflows() - flow.outflows(), flow.net());
        DashboardView.NatureFlow operating = flow.natures().get(0);
        assertEquals(TransactionNature.OPERATING, operating.nature());
        assertEquals(150_000, operating.inflows());
        assertEquals(35_000, operating.outflows());
        assertEquals(6, flow.natures().size());
    }

    @Test
    void financialChargesStandApart() {
        assertEquals(12_000, DashboardFigures.financialCharges(txs, WAYS));
    }

    @Test
    void operatingCategoriesLargestFirst() {
        List<DashboardView.Breakdown> revenue = DashboardFigures.breakdown(txs, WAYS, NAMES, TransactionDirection.INFLOW);
        assertEquals(List.of(new DashboardView.Breakdown(COLLECTIONS, "Versements", 150_000)), revenue);
        List<DashboardView.Breakdown> expenses = DashboardFigures.breakdown(txs, WAYS, NAMES, TransactionDirection.OUTFLOW);
        assertEquals(List.of(new DashboardView.Breakdown(FUEL, "Carburant", 35_000)), expenses);
    }

    @Test
    void contributionPerVehicleWithTheUnassignedRowLast() {
        List<DashboardView.VehicleRow> rows = DashboardFigures.vehicles(txs, WAYS,
                Map.of(10L, "AB-123", 11L, "CD-456", 12L, "EF-789"), List.of(10L, 11L, 12L));
        assertEquals(4, rows.size());
        assertEquals(new DashboardView.VehicleRow(10L, "AB-123", 100_000, 30_000, 70_000), rows.get(0));
        assertEquals(new DashboardView.VehicleRow(11L, "CD-456", 50_000, 0, 50_000), rows.get(1));
        assertEquals(new DashboardView.VehicleRow(12L, "EF-789", 0, 0, 0), rows.get(2));
        assertEquals(new DashboardView.VehicleRow(null, null, 0, 5_000, -5_000), rows.get(3));
    }

    @Test
    void marginIsTheResultOverTheRevenue() {
        DashboardView.Result r = DashboardFigures.result(new OperatingResult(200_000, 0, 50_000, 100_000), 0);
        assertEquals(50_000, r.result());
        assertEquals(2_500L, r.marginBp());
        assertNull(DashboardFigures.result(OperatingResult.ZERO, 0).marginBp());
    }
}
