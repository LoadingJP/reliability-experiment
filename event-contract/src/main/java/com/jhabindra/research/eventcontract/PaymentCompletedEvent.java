package com.jhabindra.research.eventcontract;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record PaymentCompletedEvent(
        String eventId,
        int eventVersion,
        String paymentId,
        String requestId,
        String runId,
        String accountId,
        String merchantId,
        BigDecimal amount,
        String currency,
        String idempotencyKey,
        Instant completedAt) {

    public static final int SCHEMA_VERSION = 1;

    public static PaymentCompletedEvent from(
            String paymentId,
            String requestId,
            String runId,
            String accountId,
            String merchantId,
            BigDecimal amount,
            String currency,
            String idempotencyKey) {
        return new PaymentCompletedEvent(
                "evt-" + paymentId,
                SCHEMA_VERSION,
                paymentId,
                requestId,
                runId,
                accountId,
                merchantId,
                amount,
                currency.toUpperCase(Locale.ROOT),
                idempotencyKey,
                Instant.now());
    }
}
