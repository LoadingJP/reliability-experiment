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
        ErrorCategory errorCategory) {
}
