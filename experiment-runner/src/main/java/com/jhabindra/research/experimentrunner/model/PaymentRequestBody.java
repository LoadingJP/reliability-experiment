package com.jhabindra.research.experimentrunner.model;

import java.math.BigDecimal;

public record PaymentRequestBody(
        String requestId,
        String runId,
        String accountId,
        String merchantId,
        BigDecimal amount,
        String currency,
        String idempotencyKey) {
}
