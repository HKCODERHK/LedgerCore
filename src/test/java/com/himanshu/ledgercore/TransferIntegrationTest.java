package com.himanshu.ledgercore;

import com.himanshu.ledgercore.account.Account;
import com.himanshu.ledgercore.account.AccountRepository;
import com.himanshu.ledgercore.account.AccountService;
import com.himanshu.ledgercore.common.InsufficientFundsException;
import com.himanshu.ledgercore.ledger.EntryType;
import com.himanshu.ledgercore.ledger.LedgerEntry;
import com.himanshu.ledgercore.ledger.LedgerEntryRepository;
import com.himanshu.ledgercore.transfer.TransferRepository;
import com.himanshu.ledgercore.transfer.TransferResult;
import com.himanshu.ledgercore.transfer.TransferService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests: the whole Spring app with a real (in-memory H2) database.
 * Not @Transactional on purpose, so each transfer commits like in production.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TransferIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired AccountService accountService;
    @Autowired TransferService transferService;
    @Autowired AccountRepository accounts;
    @Autowired TransferRepository transfers;
    @Autowired LedgerEntryRepository ledger;

    @BeforeEach
    void cleanDatabase() {
        ledger.deleteAll();
        transfers.deleteAll();
        accounts.deleteAll();
    }

    @Test
    void transferMovesMoneyAndWritesTwoLedgerEntries() {
        Account asha = accountService.open("Asha", new BigDecimal("1000.00"));
        Account ravi = accountService.open("Ravi", BigDecimal.ZERO);

        TransferResult result = transferService.transfer("key-1", asha.getId(), ravi.getId(), new BigDecimal("250.00"));

        assertFalse(result.replayed());
        assertBalance(asha.getId(), "750.00");
        assertBalance(ravi.getId(), "250.00");

        List<LedgerEntry> entries = ledger.findByTransferId(result.transfer().getId());
        assertEquals(2, entries.size());
        BigDecimal debits = sum(entries, EntryType.DEBIT);
        BigDecimal credits = sum(entries, EntryType.CREDIT);
        assertEquals(0, debits.compareTo(credits), "double-entry: debits must equal credits");
    }

    @Test
    void sameIdempotencyKeyNeverChargesTwice() {
        Account asha = accountService.open("Asha", new BigDecimal("1000.00"));
        Account ravi = accountService.open("Ravi", BigDecimal.ZERO);

        TransferResult first = transferService.transfer("key-2", asha.getId(), ravi.getId(), new BigDecimal("100.00"));
        TransferResult retry = transferService.transfer("key-2", asha.getId(), ravi.getId(), new BigDecimal("100.00"));

        assertFalse(first.replayed());
        assertTrue(retry.replayed());
        assertEquals(first.transfer().getId(), retry.transfer().getId());
        assertEquals(1, transfers.count());
        assertBalance(asha.getId(), "900.00");
    }

    /** 10 threads each try to send 100 from an account holding 500: exactly 5 may succeed. */
    @Test
    void concurrentTransfersNeverOverdrawTheAccount() throws Exception {
        Account asha = accountService.open("Asha", new BigDecimal("500.00"));
        Account ravi = accountService.open("Ravi", BigDecimal.ZERO);

        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startTogether = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        List<Future<Object>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            String key = "parallel-" + i;
            futures.add(pool.submit(() -> {
                startTogether.await();
                try {
                    transferService.transfer(key, asha.getId(), ravi.getId(), new BigDecimal("100.00"));
                    succeeded.incrementAndGet();
                } catch (InsufficientFundsException e) {
                    rejected.incrementAndGet();
                }
                return null;
            }));
        }
        startTogether.countDown();
        for (Future<Object> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(5, succeeded.get());
        assertEquals(5, rejected.get());
        assertBalance(asha.getId(), "0.00");
        assertBalance(ravi.getId(), "500.00");
    }

    /** 8 threads retry the SAME request at the same moment: only one transfer may exist. */
    @Test
    void concurrentRetriesWithTheSameKeyCreateOneTransfer() throws Exception {
        Account asha = accountService.open("Asha", new BigDecimal("1000.00"));
        Account ravi = accountService.open("Ravi", BigDecimal.ZERO);

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startTogether = new CountDownLatch(1);
        List<Future<TransferResult>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                startTogether.await();
                return transferService.transfer("same-key", asha.getId(), ravi.getId(), new BigDecimal("100.00"));
            }));
        }
        startTogether.countDown();
        int created = 0;
        for (Future<TransferResult> f : futures) {
            if (!f.get(30, TimeUnit.SECONDS).replayed()) {
                created++;
            }
        }
        pool.shutdown();

        assertEquals(1, created);
        assertEquals(1, transfers.count());
        assertBalance(asha.getId(), "900.00");
        assertBalance(ravi.getId(), "100.00");
    }

    @Test
    void restApiCreatesThenReplaysAndValidates() throws Exception {
        Account asha = accountService.open("Asha", new BigDecimal("1000.00"));
        Account ravi = accountService.open("Ravi", BigDecimal.ZERO);
        String body = """
                {"fromAccountId": %d, "toAccountId": %d, "amount": 100.00}
                """.formatted(asha.getId(), ravi.getId());

        mvc.perform(post("/api/transfers").header("Idempotency-Key", "api-1")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.replayed").value(false));

        mvc.perform(post("/api/transfers").header("Idempotency-Key", "api-1")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replayed").value(true));

        // Missing Idempotency-Key header -> 400
        mvc.perform(post("/api/transfers")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        // Negative amount -> 400 (bean validation)
        String negative = """
                {"fromAccountId": %d, "toAccountId": %d, "amount": -5}
                """.formatted(asha.getId(), ravi.getId());
        mvc.perform(post("/api/transfers").header("Idempotency-Key", "api-2")
                        .contentType(MediaType.APPLICATION_JSON).content(negative))
                .andExpect(status().isBadRequest());

        // More than the balance -> 422
        String tooMuch = """
                {"fromAccountId": %d, "toAccountId": %d, "amount": 99999.00}
                """.formatted(asha.getId(), ravi.getId());
        mvc.perform(post("/api/transfers").header("Idempotency-Key", "api-3")
                        .contentType(MediaType.APPLICATION_JSON).content(tooMuch))
                .andExpect(status().is(422));
    }

    private void assertBalance(Long accountId, String expected) {
        BigDecimal actual = accounts.findById(accountId).orElseThrow().getBalance();
        assertEquals(0, actual.compareTo(new BigDecimal(expected)),
                "account " + accountId + " balance was " + actual);
    }

    private BigDecimal sum(List<LedgerEntry> entries, EntryType type) {
        return entries.stream()
                .filter(e -> e.getType() == type)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
