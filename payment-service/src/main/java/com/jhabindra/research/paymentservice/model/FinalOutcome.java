package com.jhabindra.research.paymentservice.model;

public enum FinalOutcome {
    PAYMENT_APPROVED,
    FRAUD_REJECTED,
    DOWNSTREAM_FAILURE,
    RESILIENCE_REJECTED,
    INTERNAL_FAILURE
}
