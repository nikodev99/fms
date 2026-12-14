package org.gu.fms.server.planning.api;

import org.gu.fms.server.planning.PlanningService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Premium planning (ADR SaaS-013): owner and accountant; each endpoint checks its own feature. The scenario
 * assumptions are a settings form: /api/settings/planning.
 */
@RestController
@RequestMapping("/api/planning")
public class PlanningController {

    private final PlanningService planning;

    public PlanningController(PlanningService planning) {
        this.planning = planning;
    }

    /** Cash projection over 3, 6 or 12 months, in the three scenarios (advanced_forecasting). */
    @GetMapping("/forecast")
    public PlanningViews.ForecastView forecast(@RequestParam(defaultValue = "6") int horizon) {
        return planning.forecast(horizon);
    }

    /** Break-even, ROI and payback of each vehicle (vehicle_economics). */
    @GetMapping("/vehicles")
    public PlanningViews.VehiclesView vehicles() {
        return planning.vehicles();
    }

    /** Simulation of new vehicles in the three scenarios (fleet_simulation). */
    @PostMapping("/expansion")
    public PlanningViews.ExpansionView expansion(@RequestBody PlanningViews.ExpansionRequest request) {
        return planning.expansion(request);
    }

    /** Comparison of financing offers (financing_analysis). */
    @PostMapping("/financing")
    public PlanningViews.FinancingView financing(@RequestBody PlanningViews.FinancingRequest request) {
        return planning.financing(request);
    }
}
