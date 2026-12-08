package org.gu.fms.server.finance.api;

import org.gu.fms.server.finance.ClosingService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Cash closings by period. No DELETE: the last closing of an account is reopened (owner) with a reason. */
@RestController
@RequestMapping("/api/closings")
public class ClosingController {

    private final ClosingService closings;

    public ClosingController(ClosingService closings) {
        this.closings = closings;
    }

    @GetMapping
    public List<ClosingRowView> rows() {
        return closings.rows();
    }

    @GetMapping("/history")
    public List<ClosingView> history(@RequestParam(required = false) Long accountId) {
        return closings.history(accountId);
    }

    @PostMapping
    public ClosingView close(@RequestBody CloseRequest request) {
        return closings.close(request);
    }

    @PostMapping("/{id}/reopen")
    public ClosingView reopen(@PathVariable long id, @RequestBody ReasonRequest request) {
        return closings.reopen(id, request.reason());
    }
}
