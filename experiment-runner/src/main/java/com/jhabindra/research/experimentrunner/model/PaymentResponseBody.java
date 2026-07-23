package com.jhabindra.research.experimentrunner.model;

public record PaymentResponseBody(
        String paymentId,
        String requestId,
        String runId,
        String paymentStatus,
        String fraudDecision,
        String resilienceMode,
        String ablationCell,
        String finalOutcome,
        long totalLatencyMs,
        int fraudServiceCallCount,
        int retryCount,
        String errorCategory,
        boolean duplicate,
        String idempotencyMode,
        String idempotencyStatus,
        String originalPaymentId,
        String conflictReason) {
}
