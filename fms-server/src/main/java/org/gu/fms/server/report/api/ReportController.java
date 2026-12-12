package org.gu.fms.server.report.api;

import org.gu.fms.server.report.ReportService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Standard reports (ADR SaaS-009): owner and accountant, each with its feature. */
@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    /** {@code vehicle_profitability}; months yyyy-MM. */
    @GetMapping("/vehicles")
    public ReportViews.VehiclesReport vehicles(@RequestParam String from, @RequestParam String to) {
        return reports.vehicles(from, to);
    }

    /** {@code driver_comparison}; dates yyyy-MM-dd, at most 366 days, may end in the future. */
    @GetMapping("/drivers")
    public ReportViews.DriversReport drivers(@RequestParam String from, @RequestParam String to) {
        return reports.drivers(from, to);
    }

    /** {@code period_comparison}; month yyyy-MM, this month by default. */
    @GetMapping("/comparison")
    public ReportViews.ComparisonReport comparison(@RequestParam(required = false) String month) {
        return reports.comparison(month);
    }

    /** {@code cash_forecast}. */
    @GetMapping("/forecast")
    public ReportViews.ForecastReport forecast() {
        return reports.forecast();
    }

    /** {@code advanced_loans}. */
    @GetMapping("/loans/{id}")
    public ReportViews.LoanStatement loan(@PathVariable long id) {
        return reports.loan(id);
    }
}
