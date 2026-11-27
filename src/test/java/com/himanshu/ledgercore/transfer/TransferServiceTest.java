package com.himanshu.ledgercore.transfer;

import com.himanshu.ledgercore.account.Account;
import com.himanshu.ledgercore.account.AccountRepository;
import com.himanshu.ledgercore.common.IdempotencyConflictException;
import com.himanshu.ledgercore.common.InsufficientFundsException;
import com.himanshu.ledgercore.ledger.LedgerEntryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Unit tests: the service alone, with fake (mock) repositories. No database, no Spring. */
@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    @Mock AccountRepository accounts;
    @Mock TransferRepository transfers;
    @Mock LedgerEntryRepository ledger;

    @InjectMocks TransferService service;

    @Test
    void rejectsTransferToTheSameAccount() {
        assertThrows(IllegalArgumentException.class,
                () -> service.transfer("k1", 1L, 1L, new BigDecimal("10.00")));
        verifyNoInteractions(accounts, transfers, ledger);
    }

    @Test
    void rejectsMissingIdempotencyKey() {
        assertThrows(IllegalArgumentException.class,
                () -> service.transfer(" ", 1L, 2L, new BigDecimal("10.00")));
        verifyNoInteractions(accounts, transfers, ledger);
    }

    @Test
    void rejectsWhenBalanceIsTooLow() {
        Account from = new Account("Asha", "INR", new BigDecimal("50.00"));
        Account to = new Account("Ravi", "INR", BigDecimal.ZERO);
        when(accounts.findByIdForUpdate(1L)).thenReturn(Optional.of(from));
        when(accounts.findByIdForUpdate(2L)).thenReturn(Optional.of(to));
        when(transfers.findByIdempotencyKey("k1")).thenReturn(Optional.empty());

        assertThrows(InsufficientFundsException.class,
                () -> service.transfer("k1", 1L, 2L, new BigDecimal("100.00")));

        verify(transfers, never()).save(any());
        verifyNoInteractions(ledger);
        assertEquals(0, from.getBalance().compareTo(new BigDecimal("50.00")));
    }

    @Test
    void replaysAnEarlierTransferWithTheSameKey() {
        Account from = new Account("Asha", "INR", new BigDecimal("500.00"));
        Account to = new Account("Ravi", "INR", BigDecimal.ZERO);
        Transfer earlier = new Transfer("k1", 1L, 2L, new BigDecimal("100.00"));
        when(accounts.findByIdForUpdate(1L)).thenReturn(Optional.of(from));
        when(accounts.findByIdForUpdate(2L)).thenReturn(Optional.of(to));
        when(transfers.findByIdempotencyKey("k1")).thenReturn(Optional.of(earlier));

        TransferResult result = service.transfer("k1", 1L, 2L, new BigDecimal("100.00"));

        assertTrue(result.replayed());
        verify(transfers, never()).save(any());
        assertEquals(0, from.getBalance().compareTo(new BigDecimal("500.00")), "no second debit");
    }

    @Test
    void rejectsSameKeyUsedForADifferentTransfer() {
        Account from = new Account("Asha", "INR", new BigDecimal("500.00"));
        Account to = new Account("Ravi", "INR", BigDecimal.ZERO);
        when(accounts.findByIdForUpdate(1L)).thenReturn(Optional.of(from));
        when(accounts.findByIdForUpdate(2L)).thenReturn(Optional.of(to));
        when(transfers.findByIdempotencyKey("k1"))
                .thenReturn(Optional.of(new Transfer("k1", 1L, 2L, new BigDecimal("100.00"))));

        assertThrows(IdempotencyConflictException.class,
                () -> service.transfer("k1", 1L, 2L, new BigDecimal("999.00")));
    }
}
