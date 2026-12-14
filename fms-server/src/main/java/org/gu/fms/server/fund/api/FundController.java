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
 * Envelopes (GL, ADR SaaS-009 / SaaS-010). Read: owner and accountant (the month's plan in every plan). Transfers:
 * owner; categories paid by an envelope: owner and accountant; both with {@code fund_accounting}.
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

    /** Open (Standard), frozen (Basic after Standard) or locked (Basic, never used): the menu and the page. */
    @GetMapping("/status")
    public FundViews.FundsStatus status() {
        return funds.status();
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

    /** Categories covered by a provision rule (Settings › Provisions), its envelope created if needed. */
    @PutMapping("/rules/{ruleId}/categories")
    public FundViews.FundsView ruleCategories(@PathVariable long ruleId,
                                              @RequestBody FundViews.CategoriesRequest request) {
        return funds.ruleCategories(ruleId, request.categoryIds());
    }

    /** The envelope that pays a category by default (Settings › Categories); {@code fundId} null = the owner's. */
    @PutMapping("/cover/{categoryId}")
    public FundViews.FundsView cover(@PathVariable long categoryId, @RequestBody FundViews.CoverRequest request) {
        return funds.coverCategory(categoryId, request.fundId());
    }

    /** Daily cash page: where the day's collections go (validated, and the rest if validated now). */
    @GetMapping("/day")
    public FundViews.DayView day(@RequestParam(required = false) String date) {
        return funds.day(date);
    }

    /** Gaps register of the payslips of the months [from, to] (yyyy-MM). */
    @GetMapping("/gaps")
    public List<FundViews.GapView> gaps(@RequestParam String from, @RequestParam String to) {
        return funds.gaps(from, to);
    }
}
