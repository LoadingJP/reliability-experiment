package com.jhabindra.research.experimentrunner.config;

public enum IdempotencyKeyStrategy {
    NONE,
    UNIQUE_PER_REQUEST,
    SAME_PER_SCENARIO
}
