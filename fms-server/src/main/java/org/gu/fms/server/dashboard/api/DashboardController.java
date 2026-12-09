package org.gu.fms.server.dashboard.api;

import org.gu.fms.server.dashboard.DashboardService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Dashboard of a month ({@code ?month=yyyy-MM}; the current month without it), limited to the sections of the member's role. */
@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService dashboard;

    public DashboardController(DashboardService dashboard) {
        this.dashboard = dashboard;
    }

    @GetMapping
    public DashboardView load(@RequestParam(required = false) String month) {
        return dashboard.load(month);
    }
}
