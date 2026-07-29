package com.jhabindra.research.analysis;

import com.fasterxml.jackson.databind.JsonNode;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

record ExperimentDataset(
        Path datasetPath,
        RunMetadata metadata,
        List<RequestRecord> requests,
        List<ScenarioSummaryRecord> scenarios,
        List<FailureRecord> failures,
        int metricsBeforeCount,
        int metricsAfterCount,
        List<String> warnings,
        Map<String, InputFileRecord> inputFiles) {
}

record InputFileRecord(String fileName, long sizeBytes, String sha256) {
}

record RunMetadata(
        String runId,
        Instant startedAt,
        Instant completedAt,
        String startingCommit,
        String branch,
        Map<String, ScenarioConfig> scenarios) {
}

record ScenarioConfig(
        String scenarioId,
        String family,
        String comparisonGroup,
        String fraudMode,
        String resilienceMode,
        String idempotencyMode,
        String consumerMode,
        String consumerFaultMode,
        String idempotencyKeyStrategy,
        Boolean changedPayloadDuplicate,
        Boolean dockerOnly,
        Boolean requiresEventConsumer,
        Boolean requiresExternalRestart) {
    static ScenarioConfig empty(String scenarioId) {
        return new ScenarioConfig(scenarioId, null, null, null, null, null, null, null, null, null, null, null, null);
    }
}

record RequestRecord(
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
        String conflictReason) {

    static RequestRecord fromCsv(Map<String, String> row) {
        String source = "requests.csv";
        long latency = DataParsers.requiredLong(DataParsers.required(row, "latency_ms", source), source + ".latency_ms");
        if (latency < 0) {
            throw new DataValidationException("latency_ms must be nonnegative for request "
                    + DataParsers.required(row, "request_id", source));
        }
        int concurrency = DataParsers.requiredInt(
                DataParsers.required(row, "concurrency", source), source + ".concurrency");
        if (concurrency <= 0) {
            throw new DataValidationException("concurrency must be positive for request "
                    + DataParsers.required(row, "request_id", source));
        }
        return new RequestRecord(
                DataParsers.required(row, "run_id", source),
                DataParsers.required(row, "scenario_id", source),
                DataParsers.requiredInt(DataParsers.required(row, "iteration", source), source + ".iteration"),
                DataParsers.requiredInt(DataParsers.required(row, "request_index", source), source + ".request_index"),
                DataParsers.required(row, "request_id", source),
                DataParsers.nullable(row, "idempotency_key"),
                DataParsers.nullable(row, "event_id"),
                DataParsers.requiredInstant(DataParsers.required(row, "start_time", source), source + ".start_time"),
                DataParsers.requiredInstant(DataParsers.required(row, "end_time", source), source + ".end_time"),
                latency,
                DataParsers.requiredInt(DataParsers.required(row, "http_status", source), source + ".http_status"),
                DataParsers.requiredBoolean(DataParsers.required(row, "success", source), source + ".success"),
                DataParsers.nullable(row, "payment_id"),
                DataParsers.requiredBoolean(DataParsers.required(row, "duplicate", source), source + ".duplicate"),
                DataParsers.nullable(row, "error_type"),
                DataParsers.nullable(row, "error_message"),
                DataParsers.required(row, "fraud_mode", source),
                DataParsers.required(row, "resilience_mode", source),
                DataParsers.required(row, "idempotency_mode", source),
                DataParsers.required(row, "consumer_mode", source),
                DataParsers.required(row, "consumer_fault_mode", source),
                concurrency,
                null,
                null,
                null,
                null,
                null);
    }

    RequestRecord withJsonExtras(RequestJsonExtras extras) {
        return new RequestRecord(
                runId,
                scenarioId,
                iteration,
                requestIndex,
                requestId,
                idempotencyKey,
                eventId,
                startTime,
                endTime,
                latencyMs,
                httpStatus,
                success,
                paymentId,
                duplicate,
                errorType,
                errorMessage,
                fraudMode,
                resilienceMode,
                idempotencyMode,
                consumerMode,
                consumerFaultMode,
                concurrency,
                extras == null ? null : extras.fraudServiceCallCount(),
                extras == null ? null : extras.retryCount(),
                extras == null ? null : extras.paymentStatus(),
                extras == null ? null : extras.finalOutcome(),
                extras == null ? null : extras.conflictReason());
    }
}

record RequestJsonExtras(
        String requestId,
        Integer fraudServiceCallCount,
        Integer retryCount,
        String paymentStatus,
        String finalOutcome,
        String conflictReason) {
    static RequestJsonExtras fromJson(JsonNode node, String source) {
        DataParsers.requiredText(node, "runId", source);
        DataParsers.requiredText(node, "scenarioId", source);
        DataParsers.requiredInt(node, "iteration", source);
        DataParsers.requiredInt(node, "requestIndex", source);
        String requestId = DataParsers.requiredText(node, "requestId", source);
        DataParsers.requiredInstant(node, "startTime", source);
        DataParsers.requiredInstant(node, "endTime", source);
        long latency = DataParsers.requiredLong(node, "latencyMs", source);
        if (latency < 0) {
            throw new DataValidationException("latencyMs must be nonnegative in " + source);
        }
        DataParsers.requiredInt(node, "httpStatus", source);
        DataParsers.requiredBoolean(node, "success", source);
        DataParsers.requiredText(node, "fraudMode", source);
        DataParsers.requiredText(node, "resilienceMode", source);
        DataParsers.requiredText(node, "idempotencyMode", source);
        DataParsers.requiredText(node, "consumerMode", source);
        DataParsers.requiredText(node, "consumerFaultMode", source);
        DataParsers.requiredInt(node, "concurrency", source);
        return new RequestJsonExtras(
                requestId,
                DataParsers.nullableInt(node, "fraudServiceCallCount", source),
                DataParsers.nullableInt(node, "retryCount", source),
                DataParsers.nullableText(node, "paymentStatus"),
                DataParsers.nullableText(node, "finalOutcome"),
                DataParsers.nullableText(node, "conflictReason"));
    }
}

record ScenarioSummaryRecord(
        String runId,
        String scenarioId,
        long totalRequests,
        long successfulRequests,
        long failedRequests,
        double successRate,
        long minimumLatencyMs,
        long maximumLatencyMs,
        double meanLatencyMs,
        double medianLatencyMs,
        double p95LatencyMs,
        double p99LatencyMs,
        long distinctPaymentIds,
        long duplicateResponses,
        long conflicts,
        Long observedFraudCalls,
        Double retryAmplificationFactor,
        Long ledgerEntries,
        Long duplicateLedgerEffects,
        Long preventedDuplicates,
        String scenarioStatus,
        String skipReason) {

    static ScenarioSummaryRecord fromCsv(Map<String, String> row) {
        String source = "scenario-summary.csv";
        return new ScenarioSummaryRecord(
                DataParsers.required(row, "run_id", source),
                DataParsers.required(row, "scenario_id", source),
                DataParsers.requiredLong(DataParsers.required(row, "total_requests", source), source + ".total_requests"),
                DataParsers.requiredLong(DataParsers.required(row, "successful_requests", source), source + ".successful_requests"),
                DataParsers.requiredLong(DataParsers.required(row, "failed_requests", source), source + ".failed_requests"),
                DataParsers.requiredDouble(DataParsers.required(row, "success_rate", source), source + ".success_rate"),
                DataParsers.requiredLong(DataParsers.required(row, "minimum_latency_ms", source), source + ".minimum_latency_ms"),
                DataParsers.requiredLong(DataParsers.required(row, "maximum_latency_ms", source), source + ".maximum_latency_ms"),
                DataParsers.requiredDouble(DataParsers.required(row, "mean_latency_ms", source), source + ".mean_latency_ms"),
                DataParsers.requiredDouble(DataParsers.required(row, "median_latency_ms", source), source + ".median_latency_ms"),
                DataParsers.requiredDouble(DataParsers.required(row, "p95_latency_ms", source), source + ".p95_latency_ms"),
                DataParsers.requiredDouble(DataParsers.required(row, "p99_latency_ms", source), source + ".p99_latency_ms"),
                DataParsers.requiredLong(DataParsers.required(row, "distinct_payment_ids", source), source + ".distinct_payment_ids"),
                DataParsers.requiredLong(DataParsers.required(row, "duplicate_responses", source), source + ".duplicate_responses"),
                DataParsers.requiredLong(DataParsers.required(row, "conflicts", source), source + ".conflicts"),
                DataParsers.nullableLong(row.get("observed_fraud_calls"), source + ".observed_fraud_calls"),
                DataParsers.nullableDouble(row.get("retry_amplification_factor"), source + ".retry_amplification_factor"),
                DataParsers.nullableLong(row.get("ledger_entries"), source + ".ledger_entries"),
                DataParsers.nullableLong(row.get("duplicate_ledger_effects"), source + ".duplicate_ledger_effects"),
                DataParsers.nullableLong(row.get("prevented_duplicates"), source + ".prevented_duplicates"),
                DataParsers.required(row, "scenario_status", source),
                DataParsers.nullable(row, "skip_reason"));
    }
}

record FailureRecord(
        String runId,
        String scenarioId,
        Integer iteration,
        Integer requestIndex,
        String phase,
        String errorType,
        String errorMessage,
        Instant timestamp) {
    static FailureRecord fromJson(JsonNode node, String source) {
        return new FailureRecord(
                DataParsers.requiredText(node, "runId", source),
                DataParsers.requiredText(node, "scenarioId", source),
                DataParsers.nullableInt(node, "iteration", source),
                DataParsers.nullableInt(node, "requestIndex", source),
                DataParsers.requiredText(node, "phase", source),
                DataParsers.requiredText(node, "errorType", source),
                DataParsers.nullableText(node, "errorMessage"),
                DataParsers.requiredInstant(node, "timestamp", source));
    }
}
