package com.jhabindra.research.fraudservice.model;

import java.math.BigDecimal;

/**
 * @param requestId identifies this specific call for deterministic fault-injection sampling
 *                   and for request-level result correlation. If null/blank, {@code paymentId}
 *                   is used as a fallback so ad-hoc/manual calls still work.
 * @param runId      identifies the experiment run this request belongs to; combined with {@code
 *                   requestId} and the configured seed to derive deterministic fault decisions.
 *                   If null/blank, the Fraud Service's currently configured runId (set via
 *                   {@code /admin/config}) is used.
 */
public record FraudCheckRequest(
        String paymentId,
        String accountId,
        BigDecimal amount,
        String currency,
        String merchantId,
        String requestId,
        String runId) {

    public String effectiveRequestId() {
        return (requestId == null || requestId.isBlank()) ? paymentId : requestId;
    }
}
