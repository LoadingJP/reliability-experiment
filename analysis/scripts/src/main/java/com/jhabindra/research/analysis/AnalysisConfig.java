package com.jhabindra.research.analysis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class AnalysisConfig {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String schemaVersion;
    private final int histogramBins;
    private final List<String> requiredFiles;
    private final Map<String, List<String>> csvSchemas;
    private final Map<String, List<String>> jsonSchemas;
    private final List<String> optionalRequestJsonFields;
    private final List<String> optionalScenarioConfigFields;

    private AnalysisConfig(
            String schemaVersion,
            int histogramBins,
            List<String> requiredFiles,
            Map<String, List<String>> csvSchemas,
            Map<String, List<String>> jsonSchemas,
            List<String> optionalRequestJsonFields,
            List<String> optionalScenarioConfigFields) {
        this.schemaVersion = schemaVersion;
        this.histogramBins = histogramBins;
        this.requiredFiles = List.copyOf(requiredFiles);
        this.csvSchemas = copyMap(csvSchemas);
        this.jsonSchemas = copyMap(jsonSchemas);
        this.optionalRequestJsonFields = List.copyOf(optionalRequestJsonFields);
        this.optionalScenarioConfigFields = List.copyOf(optionalScenarioConfigFields);
    }

    static AnalysisConfig load(Path path) {
        if (path == null || !Files.exists(path)) {
            return defaults();
        }
        try {
            JsonNode root = MAPPER.readTree(path.toFile());
            AnalysisConfig baseline = defaults();
            String version = textOr(root, "schemaVersion", baseline.schemaVersion);
            int bins = root.has("histogramBins") ? root.get("histogramBins").asInt() : baseline.histogramBins;
            if (bins <= 0) {
                throw new DataValidationException("histogramBins must be positive in " + path);
            }
            return new AnalysisConfig(
                    version,
                    bins,
                    arrayOr(root, "requiredFiles", baseline.requiredFiles),
                    mapOfArraysOr(root, "csvSchemas", baseline.csvSchemas),
                    mapOfArraysOr(root, "jsonSchemas", baseline.jsonSchemas),
                    arrayOr(root, "optionalRequestJsonFields", baseline.optionalRequestJsonFields),
                    arrayOr(root, "optionalScenarioConfigFields", baseline.optionalScenarioConfigFields));
        } catch (IOException e) {
            throw new DataValidationException("Unable to read analysis config: " + path, e);
        }
    }

    static AnalysisConfig defaults() {
        Map<String, List<String>> csv = new LinkedHashMap<>();
        csv.put("requests.csv", List.of(
                "run_id", "scenario_id", "iteration", "request_index", "request_id",
                "idempotency_key", "event_id", "start_time", "end_time", "latency_ms",
                "http_status", "success", "payment_id", "duplicate", "error_type",
                "error_message", "fraud_mode", "resilience_mode", "idempotency_mode",
                "consumer_mode", "consumer_fault_mode", "concurrency"));
        csv.put("scenario-summary.csv", List.of(
                "run_id", "scenario_id", "total_requests", "successful_requests",
                "failed_requests", "success_rate", "minimum_latency_ms",
                "maximum_latency_ms", "mean_latency_ms", "median_latency_ms",
                "p95_latency_ms", "p99_latency_ms", "distinct_payment_ids",
                "duplicate_responses", "conflicts", "observed_fraud_calls",
                "retry_amplification_factor", "ledger_entries", "duplicate_ledger_effects",
                "prevented_duplicates", "scenario_status", "skip_reason"));

        Map<String, List<String>> json = new LinkedHashMap<>();
        json.put("requests.json", List.of(
                "runId", "scenarioId", "iteration", "requestIndex", "requestId",
                "startTime", "endTime", "latencyMs", "httpStatus", "success",
                "fraudMode", "resilienceMode", "idempotencyMode", "consumerMode",
                "consumerFaultMode", "concurrency"));
        json.put("scenario-summary.json", List.of(
                "runId", "scenarioId", "totalRequests", "successfulRequests",
                "failedRequests", "successRate", "minimumLatencyMs", "maximumLatencyMs",
                "meanLatencyMs", "medianLatencyMs", "p95LatencyMs", "p99LatencyMs",
                "distinctPaymentIds", "duplicateResponses", "conflicts", "scenarioStatus"));
        json.put("failures.json", List.of("runId", "scenarioId", "phase", "errorType", "timestamp"));
        json.put("metrics-before.json", List.of(
                "runId", "scenarioId", "phase", "capturedAt",
                "fraudMetrics", "paymentMetrics", "eventConsumerMetrics"));
        json.put("metrics-after.json", List.of(
                "runId", "scenarioId", "phase", "capturedAt",
                "fraudMetrics", "paymentMetrics", "eventConsumerMetrics"));
        json.put("environment.json", List.of(
                "capturedAt", "javaVersion", "javaVendor", "osName", "osVersion", "osArch"));
        json.put("run-metadata.json", List.of(
                "runId", "startedAt", "completedAt", "startingCommit", "branch", "configuration"));

        return new AnalysisConfig(
                "1.0",
                30,
                List.of(
                        "environment.json", "failures.json", "metrics-after.json",
                        "metrics-before.json", "requests.csv", "requests.json",
                        "run-metadata.json", "scenario-summary.csv", "scenario-summary.json"),
                csv,
                json,
                List.of(
                        "fraudServiceCallCount", "retryCount", "paymentStatus",
                        "finalOutcome", "conflictReason", "rawResponse"),
                List.of(
                        "family", "comparisonGroup", "idempotencyKeyStrategy",
                        "changedPayloadDuplicate", "dockerOnly", "requiresEventConsumer",
                        "requiresExternalRestart"));
    }

    String schemaVersion() {
        return schemaVersion;
    }

    int histogramBins() {
        return histogramBins;
    }

    List<String> requiredFiles() {
        return requiredFiles;
    }

    List<String> requiredCsvColumns(String fileName) {
        return csvSchemas.getOrDefault(fileName, Collections.emptyList());
    }

    List<String> requiredJsonFields(String fileName) {
        return jsonSchemas.getOrDefault(fileName, Collections.emptyList());
    }

    List<String> optionalRequestJsonFields() {
        return optionalRequestJsonFields;
    }

    List<String> optionalScenarioConfigFields() {
        return optionalScenarioConfigFields;
    }

    private static String textOr(JsonNode node, String field, String fallback) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? fallback : value.asText();
    }

    private static List<String> arrayOr(JsonNode node, String field, List<String> fallback) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return fallback;
        }
        if (!value.isArray()) {
            throw new DataValidationException(field + " must be an array in analysis config");
        }
        List<String> values = new ArrayList<>();
        value.forEach(item -> values.add(item.asText()));
        return values;
    }

    private static Map<String, List<String>> mapOfArraysOr(
            JsonNode node,
            String field,
            Map<String, List<String>> fallback) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return fallback;
        }
        if (!value.isObject()) {
            throw new DataValidationException(field + " must be an object in analysis config");
        }
        Map<String, List<String>> result = new LinkedHashMap<>();
        value.fields().forEachRemaining(entry -> {
            if (!entry.getValue().isArray()) {
                throw new DataValidationException(field + "." + entry.getKey() + " must be an array");
            }
            List<String> values = new ArrayList<>();
            entry.getValue().forEach(item -> values.add(item.asText()));
            result.put(entry.getKey(), values);
        });
        return result;
    }

    private static Map<String, List<String>> copyMap(Map<String, List<String>> input) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        input.forEach((key, value) -> result.put(key, List.copyOf(value)));
        return Collections.unmodifiableMap(result);
    }
}
