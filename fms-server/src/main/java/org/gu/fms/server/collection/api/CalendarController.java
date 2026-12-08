package org.gu.fms.server.collection.api;

import org.gu.fms.server.collection.CollectionCalendarService;
import org.gu.fms.server.platform.crud.Inputs;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Collection calendar of a period (read by every member). */
@RestController
@RequestMapping("/api/collections/calendar")
public class CalendarController {

    private final CollectionCalendarService calendar;

    public CalendarController(CollectionCalendarService calendar) {
        this.calendar = calendar;
    }

    @GetMapping
    public CalendarView period(@RequestParam String from, @RequestParam String to) {
        return calendar.period(Inputs.date("from", from), Inputs.date("to", to));
    }
}
