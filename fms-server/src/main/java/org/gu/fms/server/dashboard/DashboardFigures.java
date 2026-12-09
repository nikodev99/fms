package org.gu.fms.server.dashboard;

import org.gu.fms.domain.finance.FinancialTransaction;
import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.domain.finance.TransactionNature;
import org.gu.fms.domain.report.OperatingResult;
import org.gu.fms.server.dashboard.api.DashboardView;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure aggregations of the dashboard (tested without a database). A reversal is counted on the side of its category
 * with its own sign, so that a reversed entry and its reversal cancel out, as in {@link OperatingResult}:
 * amount of a category of inflows = Σ signed amounts; of a category of outflows = − Σ signed amounts.
 */
final class DashboardFigures {

    /** Natures shown in the cash flow, in reading order (internal transfers are neutral and left out). */
    static final List<TransactionNature> NATURES = List.of(TransactionNature.OPERATING, TransactionNature.PAYROLL,
            TransactionNature.DRIVER_ACCOUNT, TransactionNature.FINANCING, TransactionNature.FINANCIAL_CHARGE,
            TransactionNature.INVESTMENT);

    private DashboardFigures() {
    }

    /** Amount of {@code t} for its category: + for what came in through an inflow category, + for what went out. */
    static long categoryAmount(FinancialTransaction t, Map<Long, TransactionDirection> ways) {
        TransactionDirection way = ways.getOrDefault(t.categoryId(), t.direction());
        return way == TransactionDirection.INFLOW ? t.signedMinor() : -t.signedMinor();
    }

    static boolean inflowCategory(FinancialTransaction t, Map<Long, TransactionDirection> ways) {
        return ways.getOrDefault(t.categoryId(), t.direction()) == TransactionDirection.INFLOW;
    }

    static DashboardView.CashFlow cashFlow(Collection<FinancialTransaction> txs, Map<Long, TransactionDirection> ways) {
        Map<TransactionNature, long[]> byNature = new EnumMap<>(TransactionNature.class);
        for (FinancialTransaction t : txs) {
            if (t.nature() == TransactionNature.TRANSFER) {
                continue;
            }
            long[] acc = byNature.computeIfAbsent(t.nature(), k -> new long[2]);
            acc[inflowCategory(t, ways) ? 0 : 1] += categoryAmount(t, ways);
        }
        List<DashboardView.NatureFlow> natures = new ArrayList<>();
        long in = 0;
        long out = 0;
        for (TransactionNature n : NATURES) {
            long[] acc = byNature.getOrDefault(n, new long[2]);
            in += acc[0];
            out += acc[1];
            natures.add(new DashboardView.NatureFlow(n, acc[0], acc[1], acc[0] - acc[1]));
        }
        return new DashboardView.CashFlow(in, out, in - out, List.copyOf(natures));
    }

    /** Financial charges of the period (loan interest and insurance): outside the operating result, shown apart. */
    static long financialCharges(Collection<FinancialTransaction> txs, Map<Long, TransactionDirection> ways) {
        long total = 0;
        for (FinancialTransaction t : txs) {
            if (t.nature() == TransactionNature.FINANCIAL_CHARGE && !inflowCategory(t, ways)) {
                total += categoryAmount(t, ways);
            }
        }
        return total;
    }

    /** Operating categories of one side, largest first; categories netting to zero are left out. */
    static List<DashboardView.Breakdown> breakdown(Collection<FinancialTransaction> txs,
                                                   Map<Long, TransactionDirection> ways, Map<Long, String> names,
                                                   TransactionDirection side) {
        Map<Long, Long> sums = new LinkedHashMap<>();
        for (FinancialTransaction t : txs) {
            if (t.nature() != TransactionNature.OPERATING || inflowCategory(t, ways) != (side == TransactionDirection.INFLOW)) {
                continue;
            }
            sums.merge(t.categoryId(), categoryAmount(t, ways), Long::sum);
        }
        return sums.entrySet().stream().filter(e -> e.getValue() != 0)
                .map(e -> new DashboardView.Breakdown(e.getKey(), names.getOrDefault(e.getKey(), "#" + e.getKey()),
                        e.getValue()))
                .sorted(Comparator.comparingLong(DashboardView.Breakdown::amount).reversed())
                .toList();
    }

    /**
     * Operating contribution per vehicle. Every vehicle of {@code fleet} appears (zero if nothing was recorded), then
     * any other vehicle with entries, best contribution first; the entries without a vehicle form a last row (id
     * null) when there are some.
     */
    static List<DashboardView.VehicleRow> vehicles(Collection<FinancialTransaction> txs,
                                                   Map<Long, TransactionDirection> ways,
                                                   Map<Long, String> registrations, Collection<Long> fleet) {
        Map<Long, long[]> sums = new LinkedHashMap<>();
        fleet.forEach(id -> sums.put(id, new long[2]));
        long[] unassigned = new long[2];
        for (FinancialTransaction t : txs) {
            if (t.nature() != TransactionNature.OPERATING) {
                continue;
            }
            long[] acc = t.vehicleId() == null ? unassigned : sums.computeIfAbsent(t.vehicleId(), k -> new long[2]);
            acc[inflowCategory(t, ways) ? 0 : 1] += categoryAmount(t, ways);
        }
        List<DashboardView.VehicleRow> rows = new ArrayList<>();
        sums.forEach((id, acc) -> rows.add(new DashboardView.VehicleRow(id, registrations.getOrDefault(id, "#" + id),
                acc[0], acc[1], acc[0] - acc[1])));
        rows.sort(Comparator.comparingLong(DashboardView.VehicleRow::contribution).reversed()
                .thenComparing(DashboardView.VehicleRow::registration));
        if (unassigned[0] != 0 || unassigned[1] != 0) {
            rows.add(new DashboardView.VehicleRow(null, null, unassigned[0], unassigned[1],
                    unassigned[0] - unassigned[1]));
        }
        return List.copyOf(rows);
    }

    static DashboardView.Result result(OperatingResult r, long financialCharges) {
        Long margin = r.totalRevenue() == 0 ? null : Math.round(r.result() * 10_000d / r.totalRevenue());
        return new DashboardView.Result(r.revenue(), r.shortageRecovered(), r.totalRevenue(), r.operatingExpenses(),
                r.payrollCost(), r.charges(), r.result(), margin, financialCharges);
    }
}
