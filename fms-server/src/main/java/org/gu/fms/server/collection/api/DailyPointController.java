package org.gu.fms.server.collection.api;

import org.gu.fms.server.collection.DailyPointService;
import org.gu.fms.server.platform.crud.Inputs;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Daily point of a day: GET the rows, POST to validate the drivers not pointed yet (a point is never changed). */
@RestController
@RequestMapping("/api/daily-points")
public class DailyPointController {

    private final DailyPointService points;

    public DailyPointController(DailyPointService points) {
        this.points = points;
    }

    @GetMapping
    public DailyPointView day(@RequestParam String date) {
        return points.day(Inputs.date("date", date));
    }

    @PostMapping
    public DailyPointView validate(@RequestBody ValidatePointRequest request) {
        return points.validate(request);
    }
}
