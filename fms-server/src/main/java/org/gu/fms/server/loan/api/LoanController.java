package org.gu.fms.server.loan.api;

import org.gu.fms.server.finance.api.ReasonRequest;
import org.gu.fms.server.loan.LoanService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Loans and their instalments. No DELETE: a loan recorded by mistake is cancelled with a reason (its disbursement
 * reversed); a payment is reversed, the latest first.
 */
@RestController
@RequestMapping("/api/loans")
public class LoanController {

    private final LoanService loans;

    public LoanController(LoanService loans) {
        this.loans = loans;
    }

    @GetMapping
    public LoansView list() {
        return loans.list();
    }

    @GetMapping("/{id}")
    public LoanView get(@PathVariable long id) {
        return loans.get(id);
    }

    @PostMapping("/preview")
    public SchedulePreview preview(@RequestBody LoanRequest request) {
        return loans.preview(request);
    }

    @PostMapping
    public LoanView create(@RequestBody LoanRequest request) {
        return loans.create(request);
    }

    @PutMapping("/{id}")
    public LoanView update(@PathVariable long id, @RequestBody LoanRequest request) {
        return loans.update(id, request);
    }

    @PostMapping("/{id}/cancel")
    public LoanView cancel(@PathVariable long id, @RequestBody ReasonRequest request) {
        return loans.cancel(id, request.reason());
    }

    @PostMapping("/{id}/settle-before-start")
    public LoanView settle(@PathVariable long id, @RequestBody SettleRequest request) {
        return loans.settleBeforeStart(id, request.upToSeq());
    }

    @PostMapping("/{id}/undo-settlements")
    public LoanView undoSettlements(@PathVariable long id, @RequestBody ReasonRequest request) {
        return loans.undoSettlements(id, request.reason());
    }

    @PostMapping("/instalments/{instalmentId}/pay")
    public LoanView pay(@PathVariable long instalmentId, @RequestBody InstalmentPaymentRequest request) {
        return loans.pay(instalmentId, request);
    }

    @PostMapping("/instalments/{instalmentId}/reverse")
    public LoanView reverse(@PathVariable long instalmentId, @RequestBody ReasonRequest request) {
        return loans.reversePayment(instalmentId, request.reason());
    }
}
