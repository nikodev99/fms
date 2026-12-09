package org.gu.fms.server.payroll.api;

import org.gu.fms.server.finance.api.TransactionView;
import org.gu.fms.server.payroll.AdvanceService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Salary advances and their cash repayments; reversed from the Transactions screen (owner). */
@RestController
@RequestMapping("/api/advances")
public class AdvanceController {

    private final AdvanceService advances;

    public AdvanceController(AdvanceService advances) {
        this.advances = advances;
    }

    @GetMapping
    public List<TransactionView> movements() {
        return advances.movements();
    }

    @PostMapping
    public TransactionView grant(@RequestBody AdvanceRequest request) {
        return advances.grant(request);
    }

    @PostMapping("/repayments")
    public TransactionView repay(@RequestBody AdvanceRequest request) {
        return advances.repay(request);
    }
}
