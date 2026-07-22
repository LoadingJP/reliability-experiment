package com.jhabindra.research.paymentservice.idempotency;

public enum IdempotencyMode {
    NONE,
    NON_ATOMIC,
    ATOMIC;

    public static IdempotencyMode from(String value) {
        if (value == null) {
            return NONE;
        }
        return switch (value.trim().toUpperCase()) {
            case "NONE" -> NONE;
            case "NON_ATOMIC" -> NON_ATOMIC;
            case "ATOMIC" -> ATOMIC;
            default -> throw new IllegalArgumentException("Unsupported idempotency mode: " + value);
        };
    }
}
