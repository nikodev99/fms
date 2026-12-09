package org.gu.fms.server.dashboard;

import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.domain.finance.TransactionNature;
import org.gu.fms.domain.report.OperatingResult;
import org.gu.fms.domain.report.TransactionTotal;
import org.gu.fms.server.dashboard.api.DashboardView;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure aggregations of the dashboard (tested without a database), over the totals the database groups by month,
 * category, nature, direction and vehicle ({@link TransactionTotal}). A reversal is counted on the side of its
 * category with its own sign, so that a reversed entry and its reversal cancel out, as in {@link OperatingResult}:
 * amount of a category of inflows = Σ signed amounts; of a category of outflows = − Σ signed amounts.
 */
final class DashboardFigures {

    /** Natures shown in the cash flow, in reading order (internal transfers are neutral and left out). */
    static final List<TransactionNature> NATURES = List.of(TransactionNature.OPERATING, TransactionNature.PAYROLL,
            TransactionNature.DRIVER_ACCOUNT, TransactionNature.FINANCING, TransactionNature.FINANCIAL_CHARGE,
            TransactionNature.INVESTMENT);

    /** Lines of each side of the categories (the rest is grouped as "others"). */
    static final int TOP = 6;

    private DashboardFigures() {
    }

    static boolean inflowCategory(TransactionTotal t, Map<Long, TransactionDirection> ways) {
        return t.categoryDirection(ways) == TransactionDirection.INFLOW;
    }

    static DashboardView.CashFlow cashFlow(Collection<TransactionTotal> totals, Map<Long, TransactionDirection> ways) {
        Map<TransactionNature, long[]> byNature = new EnumMap<>(TransactionNature.class);
        for (TransactionTotal t : totals) {
            if (t.nature() == TransactionNature.TRANSFER) {
                continue;
            }
            long[] acc = byNature.computeIfAbsent(t.nature(), _ -> new long[2]);
            acc[inflowCategory(t, ways) ? 0 : 1] += t.categoryAmount(ways);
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

    /** Financial charges (loan interest and insurance): outside the operating result, shown apart. */
    static long financialCharges(Collection<TransactionTotal> totals, Map<Long, TransactionDirection> ways) {
        long total = 0;
        for (TransactionTotal t : totals) {
            if (t.nature() == TransactionNature.FINANCIAL_CHARGE && !inflowCategory(t, ways)) {
                total += t.categoryAmount(ways);
            }
        }
        return total;
    }

    /**
     * Operating categories of one side, largest first, at most {@link #TOP} lines: past them, the rest is one
     * "others" line. On the expenses side the employer cost of the payslips ({@code payrollCost}) ranks as one line.
     * Lines netting to zero are left out.
     */
    static List<DashboardView.Breakdown> breakdown(Collection<TransactionTotal> totals,
                                                   Map<Long, TransactionDirection> ways, Map<Long, String> names,
                                                   TransactionDirection side, long payrollCost) {
        Map<Long, Long> sums = new LinkedHashMap<>();
        for (TransactionTotal t : totals) {
            if (t.nature() != TransactionNature.OPERATING || inflowCategory(t, ways) != (side == TransactionDirection.INFLOW)) {
                continue;
            }
            sums.merge(t.categoryId(), t.categoryAmount(ways), Long::sum);
        }
        List<DashboardView.Breakdown> lines = new ArrayList<>();
        sums.forEach((id, amount) -> {
            if (amount != 0) {
                lines.add(new DashboardView.Breakdown(DashboardView.BreakdownKind.CATEGORY, id,
                        names.getOrDefault(id, "#" + id), amount));
            }
        });
        if (side == TransactionDirection.OUTFLOW && payrollCost != 0) {
            lines.add(new DashboardView.Breakdown(DashboardView.BreakdownKind.PAYROLL, null, null, payrollCost));
        }
        lines.sort(Comparator.comparingLong(DashboardView.Breakdown::amount).reversed());
        if (lines.size() <= TOP) {
            return List.copyOf(lines);
        }
        List<DashboardView.Breakdown> top = new ArrayList<>(lines.subList(0, TOP));
        long others = lines.subList(TOP, lines.size()).stream().mapToLong(DashboardView.Breakdown::amount).sum();
        top.add(new DashboardView.Breakdown(DashboardView.BreakdownKind.OTHERS, null, null, others));
        return List.copyOf(top);
    }

    /**
     * Operating contribution per vehicle. Every vehicle of {@code fleet} appears (zero if nothing was recorded), then
     * any other vehicle with entries, best contribution first; the entries without a vehicle form a last row (id
     * null) when there are some.
     */
    static List<DashboardView.VehicleRow> vehicles(Collection<TransactionTotal> totals,
                                                   Map<Long, TransactionDirection> ways,
                                                   Map<Long, String> registrations, Collection<Long> fleet) {
        Map<Long, long[]> sums = new LinkedHashMap<>();
        fleet.forEach(id -> sums.put(id, new long[2]));
        long[] unassigned = new long[2];
        for (TransactionTotal t : totals) {
            if (t.nature() != TransactionNature.OPERATING) {
                continue;
            }
            long[] acc = t.vehicleId() == null ? unassigned : sums.computeIfAbsent(t.vehicleId(), _ -> new long[2]);
            acc[inflowCategory(t, ways) ? 0 : 1] += t.categoryAmount(ways);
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
