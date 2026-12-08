package org.gu.fms.server.finance.api;

import org.gu.fms.server.finance.TransferService;
import org.gu.fms.server.platform.crud.Inputs;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Internal transfers between accounts. No PUT, no DELETE: a transfer is reversed as a whole (owner). */
@RestController
@RequestMapping("/api/transfers")
public class TransferController {

    private final TransferService transfers;

    public TransferController(TransferService transfers) {
        this.transfers = transfers;
    }

    @GetMapping
    public List<TransferView> list(@RequestParam String from, @RequestParam String to) {
        return transfers.list(Inputs.date("from", from), Inputs.date("to", to));
    }

    @PostMapping
    public ResponseEntity<TransferView> create(@RequestBody TransferRequest request) {
        return ResponseEntity.status(201).body(transfers.create(request));
    }

    @PostMapping("/{id}/reverse")
    public TransferView reverse(@PathVariable long id, @RequestBody ReasonRequest request) {
        return transfers.reverse(id, request.reason());
    }
}
