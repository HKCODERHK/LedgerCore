package com.himanshu.ledgercore.web;

import com.himanshu.ledgercore.account.Account;
import com.himanshu.ledgercore.account.AccountService;
import com.himanshu.ledgercore.web.dto.Dtos.AccountResponse;
import com.himanshu.ledgercore.web.dto.Dtos.LedgerEntryResponse;
import com.himanshu.ledgercore.web.dto.Dtos.OpenAccountRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    /** POST /api/accounts  {"ownerName":"Asha","openingBalance":1000.00}  -> 201 Created */
    @PostMapping
    public ResponseEntity<AccountResponse> open(@Valid @RequestBody OpenAccountRequest request) {
        Account account = accountService.open(request.ownerName(), request.openingBalance());
        return ResponseEntity.created(URI.create("/api/accounts/" + account.getId()))
                .body(AccountResponse.from(account));
    }

    /** GET /api/accounts/1 */
    @GetMapping("/{id}")
    public AccountResponse get(@PathVariable("id") Long id) {
        return AccountResponse.from(accountService.get(id));
    }

    /** GET /api/accounts/1/entries  -> the account statement (ledger) */
    @GetMapping("/{id}/entries")
    public List<LedgerEntryResponse> entries(@PathVariable("id") Long id) {
        return accountService.statement(id).stream()
                .map(LedgerEntryResponse::from)
                .toList();
    }
}
