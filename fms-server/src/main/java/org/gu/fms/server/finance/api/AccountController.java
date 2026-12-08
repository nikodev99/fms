package org.gu.fms.server.finance.api;

import org.gu.fms.server.finance.AccountService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Treasury accounts (owner changes them, every member reads them). No DELETE: an account is deactivated. */
@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accounts;

    public AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    public AccountsView list() {
        return accounts.list();
    }

    @PostMapping
    public ResponseEntity<AccountView> create(@RequestBody AccountRequest request) {
        AccountView created = accounts.create(request);
        return ResponseEntity
                .created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri())
                .body(created);
    }

    @PutMapping("/{id}")
    public AccountView update(@PathVariable long id, @RequestBody AccountRequest request) {
        return accounts.update(id, request);
    }
}
