package org.gu.fms.server.vehicle.api;

import org.gu.fms.server.vehicle.VehicleCategoryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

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
}
