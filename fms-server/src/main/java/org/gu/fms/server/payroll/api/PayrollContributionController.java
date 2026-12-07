package org.gu.fms.server.payroll.api;

import org.gu.fms.server.payroll.PayrollContributionService;
import org.gu.fms.server.platform.crud.ReferenceController;
import org.gu.fms.server.platform.crud.ReferenceService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Settings › Payroll › Contributions and taxes. No DELETE: a row proves the rate applied to past payslips. */
@RestController
@RequestMapping("/api/payroll-contributions")
public class PayrollContributionController
        extends ReferenceController<PayrollContributionRequest, PayrollContributionView> {

    private final PayrollContributionService contributions;

    public PayrollContributionController(PayrollContributionService contributions) {
        this.contributions = contributions;
    }

    @Override
    protected ReferenceService<?, ?, PayrollContributionRequest, PayrollContributionView> service() {
        return contributions;
    }

    @Override
    protected long idOf(PayrollContributionView view) {
        return view.id();
    }
}
