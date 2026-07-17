package com.jhabindra.research.paymentservice.model;

public enum ResilienceMode {
    BASELINE,
    NAIVE_RETRY,
    CONTROLLED,
    COORDINATED;

    public static ResilienceMode from(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Resilience mode must not be blank");
        }
        try {
            return ResilienceMode.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "Unsupported resilience mode '" + value
                            + "'. Valid values: BASELINE, NAIVE_RETRY, CONTROLLED, COORDINATED");
        }
    }
}
