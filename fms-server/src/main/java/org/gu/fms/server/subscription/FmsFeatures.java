package org.gu.fms.server.subscription;

import java.util.List;

/**
 * Feature keys of the FMS catalogue (gu-subscription) that the code gates. The plan that includes each one is
 * configured in application.yml ({@code gu.subscription.catalog}), never here: this class only names the keys.
 *
 * Basic features are not listed: every plan has them, so nothing is gated (application.yml: Basic features = []).
 */
public final class FmsFeatures {

    /**
     * Repair threshold per vehicle, default threshold and "close to threshold" alert, vehicle replacement
     * assessment (decision of 06/12/2026: Standard).
     */
    public static final String REPAIR_THRESHOLD = "repair_threshold";

    /**
     * Provision bases beyond the Basic ones: % after driver pay, fixed amount per vehicle, amount per km
     * (Basic: % of collections and fixed monthly amount).
     */
    public static final String ADVANCED_PROVISIONS = "advanced_provisions";

    /**
     * Funds (GL): every provision, the salaries and each loan have their envelope on the real cash, filled at the
     * validation of the daily points, used by the outflows; the rest is the owner's (ADR SaaS-009, Standard).
     */
    public static final String FUND_ACCOUNTING = "fund_accounting";

    /**
     * Advanced loans: each loan has its fund, an instalment is paid by it or by the owner's fund only, statement of
     * the loan (paid, remaining, cover of the next instalment) (ADR SaaS-009, Standard).
     */
    public static final String ADVANCED_LOANS = "advanced_loans";

    /** True profit of each vehicle: revenue, costs, repairs, salaries and financing (Standard). */
    public static final String VEHICLE_PROFITABILITY = "vehicle_profitability";

    /** Drivers compared over a period with regularity and projection to its end (Standard). */
    public static final String DRIVER_COMPARISON = "driver_comparison";

    /** This month against the same month last year, year to date against last year (Standard). */
    public static final String PERIOD_COMPARISON = "period_comparison";

    /** Simple cash forecast: "will I have enough money next month?" (Standard; the advanced one is Premium). */
    public static final String CASH_FORECAST = "cash_forecast";

    /** Advanced forecasts and cash projections over months, three scenarios (Premium, ADR SaaS-013). */
    public static final String ADVANCED_FORECASTING = "advanced_forecasting";

    /**
     * Economics of each vehicle: daily break-even, return on investment, when it has repaid its purchase price,
     * replacement signals (Premium).
     */
    public static final String VEHICLE_ECONOMICS = "vehicle_economics";

    /** Fleet expansion simulation: new vehicles and their financing, month by month (Premium). */
    public static final String FLEET_SIMULATION = "fleet_simulation";

    /** Advanced financing analysis: financing options compared on their true cost and their weight (Premium). */
    public static final String FINANCING_ANALYSIS = "financing_analysis";

    /** A provision for one vehicle only, owed and paid by that vehicle's collections (Premium). */
    public static final String VEHICLE_PROVISIONS = "vehicle_provisions";

    /**
     * Features the web reads from the access view (GET /api/settings/access): locked fields and pages carry the
     * plans that unlock them.
     */
    public static final List<String> SETTINGS = List.of(REPAIR_THRESHOLD, ADVANCED_PROVISIONS, FUND_ACCOUNTING,
            ADVANCED_LOANS, VEHICLE_PROFITABILITY, DRIVER_COMPARISON, PERIOD_COMPARISON, CASH_FORECAST,
            ADVANCED_FORECASTING, VEHICLE_ECONOMICS, FLEET_SIMULATION, FINANCING_ANALYSIS, VEHICLE_PROVISIONS);

    private FmsFeatures() {
    }
}
