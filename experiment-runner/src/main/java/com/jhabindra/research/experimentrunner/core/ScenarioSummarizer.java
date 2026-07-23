package com.jhabindra.research.experimentrunner.core;

import com.fasterxml.jackson.databind.JsonNode;
import com.jhabindra.research.experimentrunner.model.MetricSnapshot;
import com.jhabindra.research.experimentrunner.model.RequestObservation;
import com.jhabindra.research.experimentrunner.model.ScenarioStatus;
import com.jhabindra.research.experimentrunner.model.ScenarioSummary;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public class ScenarioSummarizer {

    public ScenarioSummary summarize(
            String runId,
            String scenarioId,
            List<RequestObservation> observations,
            MetricSnapshot before,
            MetricSnapshot after,
            ScenarioStatus status,
            String skipReason) {
        List<Long> latencies = observations.stream().map(RequestObservation::latencyMs).toList();
        LatencyStats stats = LatencyStats.from(latencies);
        int total = observations.size();
        int successful = (int) observations.stream().filter(RequestObservation::success).count();
        int failed = total - successful;
        double successRate = total == 0 ? 0D : successful / (double) total;
        Set<String> paymentIds = observations.stream()
                .map(RequestObservation::paymentId)
                .filter(Objects::nonNull)
                .filter(value -> !value.isBlank())
                .collect(Collectors.toSet());
        int duplicateResponses = (int) observations.stream().filter(RequestObservation::duplicate).count();
        int conflicts = (int) observations.stream()
                .filter(observation -> observation.httpStatus() == 409
                        || (observation.conflictReason() != null && !observation.conflictReason().isBlank()))
                .count();

        Long observedFraudCalls = observedFraudCalls(observations, before, after);
        Double amplification = observedFraudCalls == null || total == 0 ? null : observedFraudCalls / (double) total;
        Long ledgerEntries = delta(before.eventConsumerMetrics(), after.eventConsumerMetrics(), "event.consumer.ledger.effects.created.total");
        Long duplicateLedgerEffects = delta(before.eventConsumerMetrics(), after.eventConsumerMetrics(), "event.consumer.ledger.effects.duplicate.total");
        Long preventedDuplicates = sumNullable(
                delta(before.paymentMetrics(), after.paymentMetrics(), "payment.idempotency.prevented.duplicate.executions.total"),
                delta(before.eventConsumerMetrics(), after.eventConsumerMetrics(), "event.consumer.ledger.effects.prevented.total"));

        return new ScenarioSummary(
                runId,
                scenarioId,
                total,
                successful,
                failed,
                successRate,
                stats.minimum(),
                stats.maximum(),
                stats.mean(),
                stats.median(),
                stats.p95(),
                stats.p99(),
                paymentIds.size(),
                duplicateResponses,
                conflicts,
                observedFraudCalls,
                amplification,
                ledgerEntries,
                duplicateLedgerEffects,
                preventedDuplicates,
                status,
                skipReason);
    }

    public ScenarioSummary skipped(String runId, String scenarioId, String reason) {
        MetricSnapshot empty = MetricSnapshots.empty(runId, scenarioId, "skipped");
        return summarize(runId, scenarioId, List.of(), empty, empty, ScenarioStatus.SKIPPED, reason);
    }

    private Long observedFraudCalls(List<RequestObservation> observations, MetricSnapshot before, MetricSnapshot after) {
        Long metricDelta = delta(before.fraudMetrics(), after.fraudMetrics(), "fraud.requests.received");
        if (metricDelta != null) {
            return metricDelta;
        }
        int responseSum = observations.stream()
                .map(RequestObservation::fraudServiceCallCount)
                .filter(Objects::nonNull)
                .mapToInt(Integer::intValue)
                .sum();
        return responseSum == 0 && observations.isEmpty() ? null : (long) responseSum;
    }

    private static Long delta(Map<String, JsonNode> before, Map<String, JsonNode> after, String metricName) {
        return MetricValues.deltaAsLong(before, after, metricName);
    }

    private static Long sumNullable(Long first, Long second) {
        if (first == null && second == null) {
            return null;
        }
        return (first == null ? 0L : first) + (second == null ? 0L : second);
    }
}
