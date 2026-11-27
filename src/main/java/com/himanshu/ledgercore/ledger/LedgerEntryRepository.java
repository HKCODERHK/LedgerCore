package com.himanshu.ledgercore.ledger;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    // Derived queries: Spring writes the SQL from the method name
    List<LedgerEntry> findByAccountIdOrderByIdAsc(Long accountId);

    List<LedgerEntry> findByTransferId(Long transferId);
}
