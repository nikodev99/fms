package org.gu.fms.server.finance.api;

import org.gu.fms.domain.finance.TransactionDirection;
import org.gu.fms.server.finance.TransactionService;
import org.gu.fms.server.platform.crud.Inputs;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The cash ledger: list of a period, direct entries, reversals. No PUT, no DELETE (instructions §4.4). */
@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final TransactionService transactions;

    public TransactionController(TransactionService transactions) {
        this.transactions = transactions;
    }

    /** {@code from} and {@code to} are ISO dates (yyyy-MM-dd), both included. */
    @GetMapping
    public TransactionsView list(@RequestParam String from, @RequestParam String to,
                                 @RequestParam(required = false) Long accountId,
                                 @RequestParam(required = false) TransactionDirection direction,
                                 @RequestParam(required = false) Long categoryId,
                                 @RequestParam(required = false) Long vehicleId) {
        return transactions.list(Inputs.date("from", from), Inputs.date("to", to), accountId, direction, categoryId,
                vehicleId);
    }

    @PostMapping
    public ResponseEntity<TransactionView> create(@RequestBody TransactionRequest request) {
        return ResponseEntity.status(201).body(transactions.create(request));
    }

    @PostMapping("/{id}/reverse")
    public TransactionView reverse(@PathVariable long id, @RequestBody ReasonRequest request) {
        return transactions.reverse(id, request.reason());
    }
}
