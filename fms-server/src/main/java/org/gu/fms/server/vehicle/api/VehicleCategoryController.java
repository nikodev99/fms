package org.gu.fms.server.vehicle.api;

import org.gu.fms.server.vehicle.VehicleCategoryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

/**
 * Vehicle categories (Settings › Fleet). Written by hand rather than with {@code DeletableReferenceController}
 * because the list keeps its {@code ?active=true} filter used by the vehicle form.
 */
@RestController
@RequestMapping("/api/vehicle-categories")
public class VehicleCategoryController {

    private final VehicleCategoryService categories;

    public VehicleCategoryController(VehicleCategoryService categories) {
        this.categories = categories;
    }

    /** {@code ?active=true}: only categories proposed for new vehicles. */
    @GetMapping
    public List<VehicleCategoryView> list(@RequestParam(defaultValue = "false") boolean active) {
        return categories.list(active);
    }

    @PostMapping
    public ResponseEntity<VehicleCategoryView> create(@RequestBody VehicleCategoryRequest request) {
        VehicleCategoryView created = categories.create(request);
        return ResponseEntity
                .created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri())
                .body(created);
    }

    @PutMapping("/{id}")
    public VehicleCategoryView update(@PathVariable long id, @RequestBody VehicleCategoryRequest request) {
        return categories.update(id, request);
    }

    /** 422 {@code reference.inUse} while a vehicle uses the category: deactivate it instead. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id, @RequestParam(required = false) Long version) {
        categories.delete(id, version);
        return ResponseEntity.noContent().build();
    }
}
