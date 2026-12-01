package org.gu.fms.server.vehicle.api;

import org.gu.fms.domain.vehicle.VehicleStatus;
import org.gu.fms.server.vehicle.VehicleService;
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
 * Vehicles of the current organisation. There is no DELETE: a vehicle leaves the fleet with the status
 * INACTIVE or SOLD and stays in the history (instructions §4.1, §15).
 */
@RestController
@RequestMapping("/api/vehicles")
public class VehicleController {

    private final VehicleService vehicles;

    public VehicleController(VehicleService vehicles) {
        this.vehicles = vehicles;
    }

    @GetMapping
    public List<VehicleView> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) VehicleStatus status
    ) {
        return vehicles.list(q, status);
    }

    @GetMapping("/{id}")
    public VehicleView get(@PathVariable long id) {
        return vehicles.get(id);
    }

    @PostMapping
    public ResponseEntity<VehicleView> create(@RequestBody VehicleRequest request) {
        VehicleView created = vehicles.create(request);
        return ResponseEntity
                .created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri())
                .body(created);
    }

    /** Full update; the body must carry the {@code version} the client loaded (optimistic lock, 409 otherwise). */
    @PutMapping("/{id}")
    public VehicleView update(@PathVariable long id, @RequestBody VehicleRequest request) {
        return vehicles.update(id, request);
    }
}
