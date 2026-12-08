package org.gu.fms.server.collection.api;

import org.gu.fms.server.collection.DriverAccountService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Driver accounts (read by every member; manual adjustment by the owner). Movements are never changed. */
@RestController
@RequestMapping("/api/driver-accounts")
public class DriverAccountController {

    private final DriverAccountService accounts;

    public DriverAccountController(DriverAccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    public DriverAccountsView list() {
        return accounts.list();
    }

    @GetMapping("/{driverId}/movements")
    public List<DriverLedgerView> movements(@PathVariable long driverId) {
        return accounts.movements(driverId);
    }

    @PostMapping("/{driverId}/adjustments")
    public DriverAccountView adjust(@PathVariable long driverId, @RequestBody AdjustmentRequest request) {
        return accounts.adjust(driverId, request);
    }
}
