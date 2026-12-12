package org.gu.fms.server.fund.api;

import org.gu.fms.server.fund.FundService;
import org.gu.fms.server.platform.crud.Inputs;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Funds (GL, ADR SaaS-009). Read: owner and accountant. Transfers and categories: owner, with {@code fund_accounting}.
 */
@RestController
@RequestMapping("/api/funds")
public class FundController {

    private final FundService funds;

    public FundController(FundService funds) {
        this.funds = funds;
    }

    @GetMapping
    public FundViews.FundsView overview(@RequestParam(required = false) String month) {
        return funds.overview(month);
    }

    @GetMapping("/{id}/entries")
    public List<FundViews.EntryView> entries(@PathVariable long id,
                                             @RequestParam String from, @RequestParam String to) {
        return funds.entries(id, Inputs.date("from", from), Inputs.date("to", to));
    }

    @PostMapping("/transfers")
    public FundViews.FundsView transfer(@RequestBody FundViews.TransferRequest request) {
        return funds.transfer(request);
    }

    @PutMapping("/{id}/categories")
    public FundViews.FundsView categories(@PathVariable long id, @RequestBody FundViews.CategoriesRequest request) {
        return funds.categories(id, request.categoryIds());
    }
}
