package com.jhabindra.research.paymentservice.model;

public record PaymentResponse(
        String paymentId,
        String requestId,
        String runId,
        PaymentStatus paymentStatus,
        FraudDecision fraudDecision,
        ResilienceMode resilienceMode,
        AblationCell ablationCell,
        FinalOutcome finalOutcome,
        long totalLatencyMs,
        int fraudServiceCallCount,
        int retryCount,
        ErrorCategory errorCategory,
        boolean duplicate,
        String idempotencyMode,
        String idempotencyStatus,
        String originalPaymentId,
        String conflictReason) {

    public PaymentResponse(
            String paymentId,
            String requestId,
            String runId,
            PaymentStatus paymentStatus,
            FraudDecision fraudDecision,
            ResilienceMode resilienceMode,
            AblationCell ablationCell,
            FinalOutcome finalOutcome,
            long totalLatencyMs,
            int fraudServiceCallCount,
            int retryCount,
            ErrorCategory errorCategory) {
        this(paymentId, requestId, runId, paymentStatus, fraudDecision, resilienceMode, ablationCell,
                finalOutcome, totalLatencyMs, fraudServiceCallCount, retryCount, errorCategory,
                false, null, null, null, null);
    }
}
