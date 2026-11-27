package com.himanshu.ledgercore.web.dto;

import com.himanshu.ledgercore.account.Account;
import com.himanshu.ledgercore.ledger.LedgerEntry;
import com.himanshu.ledgercore.transfer.Transfer;
import com.himanshu.ledgercore.transfer.TransferResult;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * DTOs (Data Transfer Objects): the shapes of JSON requests and responses.
 * Entities are never sent to the client directly.
 */
public final class Dtos {

    private Dtos() {
    }

    public record OpenAccountRequest(
            @NotBlank @Size(max = 100) String ownerName,
            @NotNull @PositiveOrZero @Digits(integer = 17, fraction = 2) BigDecimal openingBalance) {
    }

    public record AccountResponse(Long id, String ownerName, String currency,
                                  BigDecimal balance, Instant createdAt) {
        public static AccountResponse from(Account a) {
            return new AccountResponse(a.getId(), a.getOwnerName(), a.getCurrency(),
                    a.getBalance(), a.getCreatedAt());
        }
    }

    public record LedgerEntryResponse(Long id, Long transferId, String type, BigDecimal amount,
                                      BigDecimal balanceAfter, String description, Instant createdAt) {
        public static LedgerEntryResponse from(LedgerEntry e) {
            return new LedgerEntryResponse(e.getId(), e.getTransferId(), e.getType().name(),
                    e.getAmount(), e.getBalanceAfter(), e.getDescription(), e.getCreatedAt());
        }
    }

    public record TransferRequest(
            @NotNull Long fromAccountId,
            @NotNull Long toAccountId,
            @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal amount) {
    }

    public record TransferResponse(Long id, String idempotencyKey, Long fromAccountId, Long toAccountId,
                                   BigDecimal amount, String status, Instant createdAt, boolean replayed) {
        public static TransferResponse from(Transfer t, boolean replayed) {
            return new TransferResponse(t.getId(), t.getIdempotencyKey(), t.getFromAccountId(),
                    t.getToAccountId(), t.getAmount(), t.getStatus().name(), t.getCreatedAt(), replayed);
        }

        public static TransferResponse from(TransferResult r) {
            return from(r.transfer(), r.replayed());
        }
    }
}
