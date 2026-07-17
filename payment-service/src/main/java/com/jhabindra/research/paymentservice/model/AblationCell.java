package com.jhabindra.research.paymentservice.model;

/**
 * Typed ablation cells keep the experimental mechanism matrix in one place.
 */
public enum AblationCell {
    NONE(false, RetryStrategy.NONE, false, false),
    TIMEOUT_ONLY(true, RetryStrategy.NONE, false, false),
    FIXED_RETRY_ONLY(false, RetryStrategy.FIXED, false, false),
    BACKOFF_ONLY(false, RetryStrategy.BACKOFF, false, false),
    BACKOFF_JITTER_ONLY(false, RetryStrategy.BACKOFF_JITTER, false, false),
    CIRCUIT_BREAKER_ONLY(false, RetryStrategy.NONE, true, false),
    BULKHEAD_ONLY(false, RetryStrategy.NONE, false, true),
    TIMEOUT_BACKOFF_JITTER(true, RetryStrategy.BACKOFF_JITTER, false, false),
    TIMEOUT_CIRCUIT_BREAKER(true, RetryStrategy.NONE, true, false),
    TIMEOUT_BULKHEAD(true, RetryStrategy.NONE, false, true),
    CIRCUIT_BREAKER_BULKHEAD(false, RetryStrategy.NONE, true, true),
    TIMEOUT_BACKOFF_JITTER_CIRCUIT_BREAKER(true, RetryStrategy.BACKOFF_JITTER, true, false),
    FULL_RESILIENCE_STACK(true, RetryStrategy.BACKOFF_JITTER, true, true);

    private final boolean timeoutEnabled;
    private final RetryStrategy retryStrategy;
    private final boolean circuitBreakerEnabled;
    private final boolean bulkheadEnabled;

    AblationCell(
            boolean timeoutEnabled,
            RetryStrategy retryStrategy,
            boolean circuitBreakerEnabled,
            boolean bulkheadEnabled) {
        this.timeoutEnabled = timeoutEnabled;
        this.retryStrategy = retryStrategy;
        this.circuitBreakerEnabled = circuitBreakerEnabled;
        this.bulkheadEnabled = bulkheadEnabled;
    }

    public boolean timeoutEnabled() {
        return timeoutEnabled;
    }

    public RetryStrategy retryStrategy() {
        return retryStrategy;
    }

    public boolean circuitBreakerEnabled() {
        return circuitBreakerEnabled;
    }

    public boolean bulkheadEnabled() {
        return bulkheadEnabled;
    }

    public static AblationCell from(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Ablation cell must not be blank");
        }
        try {
            return AblationCell.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unsupported ablation cell '" + value + "'");
        }
    }
}
