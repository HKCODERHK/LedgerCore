package com.himanshu.ledgercore.common;

/** The same Idempotency-Key was reused for a different transfer. Mapped to HTTP 409. */
public class IdempotencyConflictException extends RuntimeException {
    public IdempotencyConflictException(String key) {
        super("Idempotency-Key '" + key + "' was already used for a different transfer");
    }
}
