package org.gu.fms.server.payroll.api;

import org.gu.fms.server.payroll.ItsBandService;
import org.gu.fms.server.platform.crud.ReferenceController;
import org.gu.fms.server.platform.crud.ReferenceService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** Settings › Payroll › ITS scale. No DELETE, as on the desktop: a wrong band is corrected, a new scale is dated. */
@RestController
@RequestMapping("/api/its-bands")
public class ItsBandController extends ReferenceController<ItsBandRequest, ItsBandView> {

    private final ItsBandService bands;

    public ItsBandController(ItsBandService bands) {
        this.bands = bands;
    }

    /** Effective dates whose scale is incomplete (no open last band) or inconsistent. */
    @GetMapping("/incomplete")
    public List<LocalDate> incomplete() {
        return bands.incompleteScales();
    }

    @Override
    protected ReferenceService<?, ?, ItsBandRequest, ItsBandView> service() {
        return bands;
    }

    @Override
    protected long idOf(ItsBandView view) {
        return view.id();
    }
}
