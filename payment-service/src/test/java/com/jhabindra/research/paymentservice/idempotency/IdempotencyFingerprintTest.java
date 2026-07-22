package com.jhabindra.research.paymentservice.idempotency;

import com.jhabindra.research.paymentservice.model.PaymentRequest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyFingerprintTest {

    @Test
    void equivalentLogicalRequestsProduceSameFingerprint() {
        PaymentRequest first = new PaymentRequest(
                "req-1",
                "run-1",
                "acct-1",
                "m-1",
                new BigDecimal("10.50"),
                "usd");
        PaymentRequest second = new PaymentRequest(
                "req-2",
                "run-2",
                "acct-1",
                "m-1",
                new BigDecimal("10.500"),
                " USD ");

        assertThat(IdempotencyFingerprint.fingerprint(first)).isEqualTo(IdempotencyFingerprint.fingerprint(second));
    }

    @Test
    void differentAmountProducesDifferentFingerprint() {
        PaymentRequest first = new PaymentRequest(
                "req-1",
                "run-1",
                "acct-1",
                "m-1",
                new BigDecimal("10.50"),
                "USD");
        PaymentRequest second = new PaymentRequest(
                "req-2",
                "run-2",
                "acct-1",
                "m-1",
                new BigDecimal("10.51"),
                "USD");

        assertThat(IdempotencyFingerprint.fingerprint(first)).isNotEqualTo(IdempotencyFingerprint.fingerprint(second));
    }
}
