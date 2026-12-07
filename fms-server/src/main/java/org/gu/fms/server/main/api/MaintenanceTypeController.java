package org.gu.fms.server.main.api;

import org.gu.fms.server.main.MaintenanceTypeService;
import org.gu.fms.server.platform.crud.DeletableReferenceController;
import org.gu.fms.server.platform.crud.ReferenceService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Settings › Fleet › Maintenance types. Deletable while no intervention or plan uses them. */
@RestController
@RequestMapping("/api/maintenance-types")
public class MaintenanceTypeController extends DeletableReferenceController<MaintenanceTypeRequest, MaintenanceTypeView> {

    private final MaintenanceTypeService types;

    public MaintenanceTypeController(MaintenanceTypeService types) {
        this.types = types;
    }

    @Override
    protected ReferenceService<?, ?, MaintenanceTypeRequest, MaintenanceTypeView> service() {
        return types;
    }

    @Override
    protected long idOf(MaintenanceTypeView view) {
        return view.id();
    }
}
