package com.himanshu.ledgercore.common;

import java.math.BigDecimal;

/**
 * Unchecked (extends RuntimeException), so @Transactional rolls back automatically.
 * Mapped to HTTP 422.
 */
public class InsufficientFundsException extends RuntimeException {
    public InsufficientFundsException(Long accountId, BigDecimal balance, BigDecimal requested) {
        super("Insufficient funds in account " + accountId
                + ": balance " + balance + ", requested " + requested);
    }
}
