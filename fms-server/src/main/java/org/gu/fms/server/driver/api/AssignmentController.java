package org.gu.fms.server.driver.api;

import org.gu.fms.server.driver.AssignmentService;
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

/** Driver ↔ vehicle assignments. No DELETE: an assignment is ended with an end date and stays in the history. */
@RestController
@RequestMapping("/api/assignments")
public class AssignmentController {

    private final AssignmentService assignments;

    public AssignmentController(AssignmentService assignments) {
        this.assignments = assignments;
    }

    /** All assignments, or those of one driver / one vehicle; most recent start first. */
    @GetMapping
    public List<AssignmentView> list(@RequestParam(required = false) Long driverId,
                                     @RequestParam(required = false) Long vehicleId) {
        return assignments.list(driverId, vehicleId);
    }

    @PostMapping
    public ResponseEntity<AssignmentView> create(@RequestBody AssignmentRequest request) {
        AssignmentView created = assignments.create(request);
        return ResponseEntity
                .created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri())
                .body(created);
    }

    @PutMapping("/{id}")
    public AssignmentView update(@PathVariable long id, @RequestBody AssignmentRequest request) {
        return assignments.update(id, request);
    }
}