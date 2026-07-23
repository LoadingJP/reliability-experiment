package com.jhabindra.research.experimentrunner.output;

import com.jhabindra.research.experimentrunner.model.RequestObservation;
import com.jhabindra.research.experimentrunner.model.ScenarioSummary;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class CsvFiles {

    static final List<String> REQUEST_HEADERS = List.of(
            "run_id",
            "scenario_id",
            "iteration",
            "request_index",
            "request_id",
            "idempotency_key",
            "event_id",
            "start_time",
            "end_time",
            "latency_ms",
            "http_status",
            "success",
            "payment_id",
            "duplicate",
            "error_type",
            "error_message",
            "fraud_mode",
            "resilience_mode",
            "idempotency_mode",
            "consumer_mode",
            "consumer_fault_mode",
            "concurrency");

    static final List<String> SUMMARY_HEADERS = List.of(
            "run_id",
            "scenario_id",
            "total_requests",
            "successful_requests",
            "failed_requests",
            "success_rate",
            "minimum_latency_ms",
            "maximum_latency_ms",
            "mean_latency_ms",
            "median_latency_ms",
            "p95_latency_ms",
            "p99_latency_ms",
            "distinct_payment_ids",
            "duplicate_responses",
            "conflicts",
            "observed_fraud_calls",
            "retry_amplification_factor",
            "ledger_entries",
            "duplicate_ledger_effects",
            "prevented_duplicates",
            "scenario_status",
            "skip_reason");

    private CsvFiles() {
    }

    public static void writeRequests(Path path, List<RequestObservation> observations) throws IOException {
        List<List<Object>> rows = new ArrayList<>();
        for (RequestObservation observation : observations) {
            rows.add(List.of(
                    value(observation.runId()),
                    value(observation.scenarioId()),
                    observation.iteration(),
                    observation.requestIndex(),
                    value(observation.requestId()),
                    value(observation.idempotencyKey()),
                    value(observation.eventId()),
                    value(observation.startTime()),
                    value(observation.endTime()),
                    observation.latencyMs(),
                    observation.httpStatus(),
                    observation.success(),
                    value(observation.paymentId()),
                    observation.duplicate(),
                    value(observation.errorType()),
                    value(observation.errorMessage()),
                    value(observation.fraudMode()),
                    value(observation.resilienceMode()),
                    value(observation.idempotencyMode()),
                    value(observation.consumerMode()),
                    value(observation.consumerFaultMode()),
                    observation.concurrency()));
        }
        write(path, REQUEST_HEADERS, rows);
    }

    public static void writeSummaries(Path path, List<ScenarioSummary> summaries) throws IOException {
        List<List<Object>> rows = new ArrayList<>();
        for (ScenarioSummary summary : summaries) {
            rows.add(List.of(
                    value(summary.runId()),
                    value(summary.scenarioId()),
                    summary.totalRequests(),
                    summary.successfulRequests(),
                    summary.failedRequests(),
                    summary.successRate(),
                    summary.minimumLatencyMs(),
                    summary.maximumLatencyMs(),
                    summary.meanLatencyMs(),
                    summary.medianLatencyMs(),
                    summary.p95LatencyMs(),
                    summary.p99LatencyMs(),
                    summary.distinctPaymentIds(),
                    summary.duplicateResponses(),
                    summary.conflicts(),
                    value(summary.observedFraudCalls()),
                    value(summary.retryAmplificationFactor()),
                    value(summary.ledgerEntries()),
                    value(summary.duplicateLedgerEffects()),
                    value(summary.preventedDuplicates()),
                    summary.scenarioStatus().name(),
                    value(summary.skipReason())));
        }
        write(path, SUMMARY_HEADERS, rows);
    }

    static String escape(Object value) {
        if (value == null) {
            return "";
        }
        String text = value instanceof Instant instant ? instant.toString() : value.toString();
        boolean quote = text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r");
        String escaped = text.replace("\"", "\"\"");
        return quote ? "\"" + escaped + "\"" : escaped;
    }

    private static void write(Path path, List<String> headers, List<List<Object>> rows) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            writer.write(String.join(",", headers));
            writer.newLine();
            for (List<Object> row : rows) {
                for (int i = 0; i < row.size(); i++) {
                    if (i > 0) {
                        writer.write(',');
                    }
                    writer.write(escape(row.get(i)));
                }
                writer.newLine();
            }
        }
    }

    private static Object value(Object value) {
        return value == null ? "" : value;
    }
}
