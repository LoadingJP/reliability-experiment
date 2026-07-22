package com.jhabindra.research.paymentservice.idempotency;

public enum IdempotencyDecisionType {
    OWNER,
    REPLAY,
    CONFLICT,
    WAIT
}
