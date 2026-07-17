package com.jhabindra.research.paymentservice.fraud;

import java.math.BigDecimal;

public record FraudCheckRequest(
        String paymentId,
        String accountId,
        BigDecimal amount,
        String currency,
        String merchantId,
        String requestId,
        String runId) {
}
