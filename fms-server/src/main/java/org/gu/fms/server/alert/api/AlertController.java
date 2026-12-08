package org.gu.fms.server.alert.api;

import org.gu.fms.server.alert.AlertService;
import org.gu.fms.server.alert.AppAlert;
import org.gu.fms.server.alert.OutOfServiceService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Alerts of the organisation, seen by the current member (who can fix what), and the "out of service" action. */
@RestController
@RequestMapping("/api/alerts")
public class AlertController {

    private final AlertService alerts;
    private final OutOfServiceService outOfService;

    public AlertController(AlertService alerts, OutOfServiceService outOfService) {
        this.alerts = alerts;
        this.outOfService = outOfService;
    }

    @GetMapping
    public List<AppAlert> list() {
        return alerts.collect();
    }

    /** Body {@code {"key": "doc:VEHICLE:12:3"}}; answers the name put out of service and the alerts after the change. */
    @PostMapping("/out-of-service")
    public OutOfServiceResult outOfService(@RequestBody OutOfServiceRequest request) {
        String name = outOfService.apply(request.key());
        return new OutOfServiceResult(name, alerts.collect());
    }

    public record OutOfServiceRequest(String key) {
    }

    public record OutOfServiceResult(String name, List<AppAlert> alerts) {
    }
}
