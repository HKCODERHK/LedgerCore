package com.himanshu.ledgercore.common;

import java.time.Instant;

/** The JSON body returned for every error. */
public record ApiError(int status, String error, String message, Instant timestamp) {

    public static ApiError of(int status, String error, String message) {
        return new ApiError(status, error, message, Instant.now());
    }
}
