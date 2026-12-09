package org.gu.fms.server.payroll.api;

import org.gu.fms.server.finance.api.ReasonRequest;
import org.gu.fms.server.payroll.PayrollService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Monthly payroll. No DELETE: a payslip is cancelled with a reason; a payment is reversed (the payslip goes back to
 * "validated"). Read by the owner and the accountant only.
 */
@RestController
@RequestMapping("/api/payroll")
public class PayrollController {

    private final PayrollService payroll;

    public PayrollController(PayrollService payroll) {
        this.payroll = payroll;
    }

    @GetMapping
    public PayrollView month(@RequestParam String period) {
        return payroll.month(period);
    }

    @PostMapping("/prepare")
    public PayrollView prepare(@RequestBody PrepareRequest request) {
        return payroll.prepare(request.period());
    }

    @PostMapping("/recompute")
    public PayrollView recomputeMonth(@RequestBody PrepareRequest request) {
        return payroll.recomputeMonth(request.period());
    }

    @GetMapping("/{id}")
    public PayslipView get(@PathVariable long id) {
        return payroll.get(id);
    }

    @PutMapping("/{id}")
    public PayslipView save(@PathVariable long id, @RequestBody PayslipRequest request) {
        return payroll.save(id, request);
    }

    @PostMapping("/{id}/recompute")
    public PayslipView recompute(@PathVariable long id) {
        return payroll.recompute(id);
    }

    @PostMapping("/{id}/validate")
    public PayslipView validate(@PathVariable long id) {
        return payroll.validate(id);
    }

    @PostMapping("/{id}/pay")
    public PayslipView pay(@PathVariable long id, @RequestBody SalaryPaymentRequest request) {
        return payroll.pay(id, request);
    }

    @PostMapping("/{id}/reverse-payment")
    public PayslipView reversePayment(@PathVariable long id, @RequestBody ReasonRequest request) {
        return payroll.reversePayment(id, request.reason());
    }

    @PostMapping("/{id}/cancel")
    public PayslipView cancel(@PathVariable long id, @RequestBody ReasonRequest request) {
        return payroll.cancel(id, request.reason());
    }
}
