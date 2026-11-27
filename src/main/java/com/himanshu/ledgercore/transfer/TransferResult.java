package com.himanshu.ledgercore.transfer;

/**
 * @param transfer the transfer that was created (or found)
 * @param replayed true when this was a retry of an earlier request with the same Idempotency-Key
 */
public record TransferResult(Transfer transfer, boolean replayed) {
}
