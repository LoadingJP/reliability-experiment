package com.jhabindra.research.paymentservice.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record PaymentRequest(
        @NotBlank String requestId,
        @NotBlank String runId,
        @NotBlank String accountId,
        @NotBlank String merchantId,
        @NotNull @Positive BigDecimal amount,
        @NotBlank String currency,
        String idempotencyKey) {

    public PaymentRequest(
            String requestId,
            String runId,
            String accountId,
            String merchantId,
            BigDecimal amount,
            String currency) {
        this(requestId, runId, accountId, merchantId, amount, currency, null);
    }
}
