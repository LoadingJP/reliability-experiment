package com.jhabindra.research.experimentrunner.model;

import java.time.Instant;

public record FailureRecord(
        String runId,
        String scenarioId,
        Integer iteration,
        Integer requestIndex,
        String phase,
        String errorType,
        String errorMessage,
        Instant timestamp) {
}
