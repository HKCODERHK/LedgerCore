package com.himanshu.ledgercore.account;

import com.himanshu.ledgercore.common.NotFoundException;
import com.himanshu.ledgercore.ledger.EntryType;
import com.himanshu.ledgercore.ledger.LedgerEntry;
import com.himanshu.ledgercore.ledger.LedgerEntryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class AccountService {

    private final AccountRepository accounts;
    private final LedgerEntryRepository ledger;

    // Constructor injection: Spring passes the repositories in (dependency injection)
    public AccountService(AccountRepository accounts, LedgerEntryRepository ledger) {
        this.accounts = accounts;
        this.ledger = ledger;
    }

    /** Opens an account; a positive opening balance is recorded as a CREDIT ledger entry. */
    @Transactional
    public Account open(String ownerName, BigDecimal openingBalance) {
        Account account = accounts.save(new Account(ownerName, "INR", openingBalance));
        if (openingBalance.signum() > 0) {
            ledger.save(new LedgerEntry(null, account.getId(), EntryType.CREDIT,
                    openingBalance, openingBalance, "Opening balance"));
        }
        return account;
    }

    @Transactional(readOnly = true)
    public Account get(Long id) {
        return accounts.findById(id)
                .orElseThrow(() -> new NotFoundException("Account " + id + " not found"));
    }

    /** Account statement: every ledger entry for the account, oldest first. */
    @Transactional(readOnly = true)
    public List<LedgerEntry> statement(Long id) {
        get(id); // 404 if the account does not exist
        return ledger.findByAccountIdOrderByIdAsc(id);
    }
}
