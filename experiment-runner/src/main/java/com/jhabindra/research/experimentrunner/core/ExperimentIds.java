package com.jhabindra.research.experimentrunner.core;

import com.jhabindra.research.experimentrunner.config.IdempotencyKeyStrategy;
import com.jhabindra.research.experimentrunner.config.ScenarioDefinition;

import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class ExperimentIds {

    private static final DateTimeFormatter RUN_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(java.time.ZoneOffset.UTC);

    private ExperimentIds() {
    }

    public static String runId(Clock clock) {
        return "run-" + RUN_FORMAT.format(clock.instant());
    }

    public static String requestId(String runId, ScenarioDefinition scenario, int iteration, int requestIndex) {
        return sanitize(runId) + "-" + sanitize(scenario.getScenarioId()) + "-i" + iteration + "-r" + requestIndex;
    }

    public static String idempotencyKey(String runId, ScenarioDefinition scenario, int iteration, int requestIndex) {
        IdempotencyKeyStrategy strategy = scenario.getIdempotencyKeyStrategy();
        if (strategy == IdempotencyKeyStrategy.NONE) {
            return null;
        }
        if (strategy == IdempotencyKeyStrategy.SAME_PER_SCENARIO) {
            return "idem-" + sanitize(runId) + "-" + sanitize(scenario.getScenarioId()) + "-i" + iteration;
        }
        return "idem-" + requestId(runId, scenario, iteration, requestIndex);
    }

    public static String eventId(String paymentId) {
        return paymentId == null || paymentId.isBlank() ? null : "evt-" + paymentId;
    }

    private static String sanitize(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "-");
    }
}
