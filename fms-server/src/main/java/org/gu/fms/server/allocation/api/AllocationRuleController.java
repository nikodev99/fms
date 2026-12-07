package org.gu.fms.server.allocation.api;

import org.gu.fms.server.allocation.AllocationRuleService;
import org.gu.fms.server.platform.crud.ReferenceController;
import org.gu.fms.server.platform.crud.ReferenceService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Settings › Payroll and provisions › Provisions. No DELETE: a provision is deactivated. */
@RestController
@RequestMapping("/api/allocation-rules")
public class AllocationRuleController extends ReferenceController<AllocationRuleRequest, AllocationRuleView> {

    private final AllocationRuleService rules;

    public AllocationRuleController(AllocationRuleService rules) {
        this.rules = rules;
    }

    @Override
    protected ReferenceService<?, ?, AllocationRuleRequest, AllocationRuleView> service() {
        return rules;
    }

    @Override
    protected long idOf(AllocationRuleView view) {
        return view.id();
    }
}
