package org.gu.fms.server.fund.api;

import org.gu.fms.server.fund.CompanyTaxService;
import org.gu.fms.server.platform.crud.DeletableReferenceController;
import org.gu.fms.server.platform.crud.ReferenceService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Settings › Payroll and provisions › Company taxes (every plan; owner and accountant write). */
@RestController
@RequestMapping("/api/company-taxes")
public class CompanyTaxController extends DeletableReferenceController<CompanyTaxRequest, CompanyTaxView> {

    private final CompanyTaxService taxes;

    public CompanyTaxController(CompanyTaxService taxes) {
        this.taxes = taxes;
    }

    @Override
    protected ReferenceService<?, ?, CompanyTaxRequest, CompanyTaxView> service() {
        return taxes;
    }

    @Override
    protected long idOf(CompanyTaxView view) {
        return view.id();
    }
}
