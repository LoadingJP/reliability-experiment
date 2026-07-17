package com.jhabindra.research.paymentservice.model;

public enum RetryStrategy {
    NONE,
    FIXED,
    BACKOFF,
    BACKOFF_JITTER
}
