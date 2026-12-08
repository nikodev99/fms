package org.gu.fms.server.driver.api;

import org.gu.fms.domain.driver.Driver;
import org.gu.fms.server.driver.DriverService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

/**
 * Drivers of the current organisation. No DELETE: a driver leaves with the status LEFT (after his assignments are
 * ended) and stays in the history (instructions §4.2, §15).
 */
@RestController
@RequestMapping("/api/drivers")
public class DriverController {

    private final DriverService drivers;

    public DriverController(DriverService drivers) {
        this.drivers = drivers;
    }

    @GetMapping
    public List<DriverView> list(@RequestParam(required = false) String q,
                                 @RequestParam(required = false) Driver.DriverStatus status) {
        return drivers.list(q, status);
    }

    @GetMapping("/{id}")
    public DriverView get(@PathVariable long id) {
        return drivers.get(id);
    }

    @PostMapping
    public ResponseEntity<DriverView> create(@RequestBody DriverRequest request) {
        DriverView created = drivers.create(request);
        return ResponseEntity
                .created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri())
                .body(created);
    }

    @PutMapping("/{id}")
    public DriverView update(@PathVariable long id, @RequestBody DriverRequest request) {
        return drivers.update(id, request);
    }
}
