package com.jhabindra.research.paymentservice.fraud;

import com.jhabindra.research.paymentservice.model.FraudDecision;

public record FraudCheckResponse(
        String requestId,
        FraudDecision fraudDecision,
        String faultMode,
        boolean faultInjected,
        long processingLatencyMs,
        long configuredDelayMs) {
}
