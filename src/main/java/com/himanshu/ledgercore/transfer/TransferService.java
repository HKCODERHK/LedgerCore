package com.himanshu.ledgercore.transfer;

import com.himanshu.ledgercore.account.Account;
import com.himanshu.ledgercore.account.AccountRepository;
import com.himanshu.ledgercore.common.IdempotencyConflictException;
import com.himanshu.ledgercore.common.NotFoundException;
import com.himanshu.ledgercore.ledger.EntryType;
import com.himanshu.ledgercore.ledger.LedgerEntry;
import com.himanshu.ledgercore.ledger.LedgerEntryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;

@Service
public class TransferService {

    private final AccountRepository accounts;
    private final TransferRepository transfers;
    private final LedgerEntryRepository ledger;

    public TransferService(AccountRepository accounts, TransferRepository transfers,
                           LedgerEntryRepository ledger) {
        this.accounts = accounts;
        this.transfers = transfers;
        this.ledger = ledger;
    }

    /**
     * Moves money from one account to another, exactly once.
     *
     * 1. Validate the input.
     * 2. Lock both account rows, always the smaller id first, so two opposite
     *    transfers (A to B and B to A) can never deadlock.
     * 3. Check the idempotency key AFTER locking: concurrent retries with the same
     *    key are serialised by the lock, so the second one sees the first one's transfer.
     * 4. Debit, credit, save the transfer and two ledger entries.
     *
     * @Transactional makes steps 2 to 4 all-or-nothing: any exception rolls everything back.
     */
    @Transactional
    public TransferResult transfer(String idempotencyKey, Long fromId, Long toId, BigDecimal amount) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key header is required");
        }
        if (idempotencyKey.length() > 64) {
            throw new IllegalArgumentException("Idempotency-Key must be at most 64 characters");
        }
        if (fromId == null || toId == null) {
            throw new IllegalArgumentException("Both account ids are required");
        }
        if (fromId.equals(toId)) {
            throw new IllegalArgumentException("Cannot transfer to the same account");
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }

        // Step 2: fixed lock order prevents deadlock
        Long firstId = fromId < toId ? fromId : toId;
        Long secondId = fromId < toId ? toId : fromId;
        Account first = lockAccount(firstId);
        Account second = lockAccount(secondId);
        Account from = fromId.equals(firstId) ? first : second;
        Account to = fromId.equals(firstId) ? second : first;

        // Step 3: idempotency
        Optional<Transfer> existing = transfers.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            Transfer previous = existing.get();
            if (!previous.matches(fromId, toId, amount)) {
                throw new IdempotencyConflictException(idempotencyKey);
            }
            return new TransferResult(previous, true);
        }

        // Step 4: move the money (debit throws InsufficientFundsException, which rolls back)
        from.debit(amount);
        to.credit(amount);

        Transfer transfer = transfers.save(new Transfer(idempotencyKey, fromId, toId, amount));
        ledger.save(new LedgerEntry(transfer.getId(), fromId, EntryType.DEBIT, amount,
                from.getBalance(), "Transfer to account " + toId));
        ledger.save(new LedgerEntry(transfer.getId(), toId, EntryType.CREDIT, amount,
                to.getBalance(), "Transfer from account " + fromId));

        return new TransferResult(transfer, false);
    }

    @Transactional(readOnly = true)
    public Transfer get(Long id) {
        return transfers.findById(id)
                .orElseThrow(() -> new NotFoundException("Transfer " + id + " not found"));
    }

    private Account lockAccount(Long id) {
        return accounts.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Account " + id + " not found"));
    }
}
