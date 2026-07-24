package com.jhabindra.research.experimentrunner.model;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;

public record RequestObservation(
        String runId,
        String scenarioId,
        int iteration,
        int requestIndex,
        String requestId,
        String idempotencyKey,
        String eventId,
        Instant startTime,
        Instant endTime,
        long latencyMs,
        int httpStatus,
        boolean success,
        String paymentId,
        boolean duplicate,
        String errorType,
        String errorMessage,
        String fraudMode,
        String resilienceMode,
        String idempotencyMode,
        String consumerMode,
        String consumerFaultMode,
        int concurrency,
        Integer fraudServiceCallCount,
        Integer retryCount,
        String paymentStatus,
        String finalOutcome,
        String conflictReason,
        JsonNode rawResponse) {
}
