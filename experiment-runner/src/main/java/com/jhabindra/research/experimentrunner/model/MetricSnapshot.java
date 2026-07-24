package com.jhabindra.research.experimentrunner.model;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.Map;

public record MetricSnapshot(
        String runId,
        String scenarioId,
        String phase,
        Instant capturedAt,
        Map<String, JsonNode> fraudMetrics,
        Map<String, JsonNode> paymentMetrics,
        Map<String, JsonNode> eventConsumerMetrics,
        JsonNode fraudStatus,
        JsonNode paymentStatus,
        JsonNode eventConsumerStatus) {
}
