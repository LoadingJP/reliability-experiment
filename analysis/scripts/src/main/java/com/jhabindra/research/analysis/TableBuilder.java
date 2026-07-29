package com.jhabindra.research.analysis;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

final class TableBuilder {
    List<GeneratedTable> buildTables(ExperimentDataset data) {
        Map<String, List<RequestRecord>> requestsByScenario = requestsByScenario(data.requests());
        Map<String, List<FailureRecord>> failuresByScenario = data.failures().stream()
                .collect(Collectors.groupingBy(FailureRecord::scenarioId, TreeMap::new, Collectors.toList()));
        List<GeneratedTable> tables = new ArrayList<>();
        tables.add(scenarioSummary(data, requestsByScenario));
        tables.add(latencySummary(data, requestsByScenario));
        tables.add(retrySummary(data, requestsByScenario));
        tables.add(failureSummary(data, requestsByScenario, failuresByScenario));
        tables.add(idempotencySummary(data, requestsByScenario));
        tables.add(kafkaDeliverySummary(data, requestsByScenario));
        tables.add(requestDistribution(data, requestsByScenario));
        tables.add(iterationSummary(data, requestsByScenario));
        return List.copyOf(tables);
    }

    private GeneratedTable scenarioSummary(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> requestsByScenario) {
        List<List<String>> rows = new ArrayList<>();
        for (ScenarioSummaryRecord summary : data.scenarios()) {
            ScenarioConfig config = configFor(data, summary.scenarioId());
            rows.add(List.of(
                    summary.scenarioId(),
                    Formatters.text(config.family()),
                    Formatters.text(config.comparisonGroup()),
                    summary.scenarioStatus(),
                    Formatters.integer(summary.totalRequests()),
                    Formatters.decimal(summary.successRate()),
                    Formatters.decimal(summary.meanLatencyMs()),
                    Formatters.decimal(summary.p95LatencyMs()),
                    Formatters.decimal(summary.retryAmplificationFactor()),
                    Formatters.integer(summary.ledgerEntries()),
                    Formatters.integer(summary.duplicateResponses()),
                    Formatters.integer(summary.conflicts()),
                    Formatters.text(summary.skipReason())));
        }
        return new GeneratedTable("scenario_summary", List.of(
                "scenario_id", "family", "comparison_group", "scenario_status",
                "total_requests", "success_rate", "mean_latency_ms", "p95_latency_ms",
                "retry_amplification_factor", "ledger_entries", "duplicate_responses",
                "conflicts", "skip_reason"), rows);
    }

    private GeneratedTable latencySummary(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> requestsByScenario) {
        List<List<String>> rows = new ArrayList<>();
        for (ScenarioSummaryRecord summary : data.scenarios()) {
            List<Long> latencies = requestsByScenario.getOrDefault(summary.scenarioId(), List.of()).stream()
                    .map(RequestRecord::latencyMs)
                    .toList();
            StatSummary stats = Stats.summarizeLongs(latencies);
            rows.add(List.of(
                    summary.scenarioId(),
                    Formatters.integer(stats.count()),
                    Formatters.integer(stats.min()),
                    Formatters.decimal(stats.q1()),
                    Formatters.decimal(stats.median()),
                    Formatters.decimal(stats.mean()),
                    Formatters.decimal(stats.q3()),
                    Formatters.decimal(stats.p95()),
                    Formatters.decimal(stats.p99()),
                    Formatters.integer(stats.max())));
        }
        return new GeneratedTable("latency_summary", List.of(
                "scenario_id", "request_count", "minimum_latency_ms", "q1_latency_ms",
                "median_latency_ms", "mean_latency_ms", "q3_latency_ms",
                "p95_latency_ms", "p99_latency_ms", "maximum_latency_ms"), rows);
    }

    private GeneratedTable retrySummary(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> requestsByScenario) {
        List<List<String>> rows = new ArrayList<>();
        for (ScenarioSummaryRecord summary : data.scenarios()) {
            List<RequestRecord> requests = requestsByScenario.getOrDefault(summary.scenarioId(), List.of());
            RetryStats retryStats = retryStats(requests);
            ScenarioConfig config = configFor(data, summary.scenarioId());
            String resilience = firstNonBlank(config.resilienceMode(), firstFromRequests(requests, RequestRecord::resilienceMode));
            rows.add(List.of(
                    summary.scenarioId(),
                    Formatters.text(resilience),
                    Formatters.integer(summary.totalRequests()),
                    Formatters.integer(summary.observedFraudCalls()),
                    Formatters.integer(retryStats.retryCountCoverage()),
                    Formatters.integer(retryStats.retryCountSum()),
                    Formatters.decimal(retryStats.meanRetryCount()),
                    Formatters.integer(retryStats.maxRetryCount()),
                    Formatters.decimal(summary.retryAmplificationFactor())));
        }
        return new GeneratedTable("retry_summary", List.of(
                "scenario_id", "resilience_mode", "total_requests", "observed_fraud_calls",
                "retry_count_coverage", "retry_count_sum", "mean_retry_count",
                "max_retry_count", "retry_amplification_factor"), rows);
    }

    private GeneratedTable failureSummary(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> requestsByScenario,
            Map<String, List<FailureRecord>> failuresByScenario) {
        List<List<String>> rows = new ArrayList<>();
        for (ScenarioSummaryRecord summary : data.scenarios()) {
            List<RequestRecord> requests = requestsByScenario.getOrDefault(summary.scenarioId(), List.of());
            List<FailureRecord> failures = failuresByScenario.getOrDefault(summary.scenarioId(), List.of());
            long unsuccessful = requests.stream().filter(request -> !request.success()).count();
            long httpErrors = requests.stream()
                    .filter(request -> request.httpStatus() == 0 || request.httpStatus() >= 400)
                    .count();
            rows.add(List.of(
                    summary.scenarioId(),
                    summary.scenarioStatus(),
                    Formatters.integer(summary.failedRequests()),
                    Formatters.integer(unsuccessful),
                    Formatters.integer(httpErrors),
                    Formatters.integer(summary.conflicts()),
                    Formatters.integer(failures.size()),
                    dominantErrorType(requests, failures),
                    Formatters.text(summary.skipReason())));
        }
        return new GeneratedTable("failure_summary", List.of(
                "scenario_id", "scenario_status", "failed_requests", "unsuccessful_observations",
                "http_error_observations", "conflicts", "failure_records",
                "dominant_error_type", "skip_reason"), rows);
    }

    private GeneratedTable idempotencySummary(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> requestsByScenario) {
        List<List<String>> rows = new ArrayList<>();
        for (ScenarioSummaryRecord summary : data.scenarios()) {
            List<RequestRecord> requests = requestsByScenario.getOrDefault(summary.scenarioId(), List.of());
            ScenarioConfig config = configFor(data, summary.scenarioId());
            String idempotencyMode = firstNonBlank(config.idempotencyMode(), firstFromRequests(requests, RequestRecord::idempotencyMode));
            long requestsWithKey = requests.stream().filter(request -> request.idempotencyKey() != null).count();
            rows.add(List.of(
                    summary.scenarioId(),
                    Formatters.text(idempotencyMode),
                    Formatters.text(config.idempotencyKeyStrategy()),
                    Formatters.integer(requestsWithKey),
                    Formatters.integer(summary.duplicateResponses()),
                    Formatters.integer(summary.conflicts()),
                    Formatters.integer(summary.preventedDuplicates()),
                    Formatters.integer(summary.distinctPaymentIds())));
        }
        return new GeneratedTable("idempotency_summary", List.of(
                "scenario_id", "idempotency_mode", "idempotency_key_strategy",
                "requests_with_idempotency_key", "duplicate_responses", "conflicts",
                "prevented_duplicates", "distinct_payment_ids"), rows);
    }

    private GeneratedTable kafkaDeliverySummary(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> requestsByScenario) {
        List<List<String>> rows = new ArrayList<>();
        for (ScenarioSummaryRecord summary : data.scenarios()) {
            List<RequestRecord> requests = requestsByScenario.getOrDefault(summary.scenarioId(), List.of());
            ScenarioConfig config = configFor(data, summary.scenarioId());
            String consumerMode = firstNonBlank(config.consumerMode(), firstFromRequests(requests, RequestRecord::consumerMode));
            String consumerFaultMode = firstNonBlank(config.consumerFaultMode(), firstFromRequests(requests, RequestRecord::consumerFaultMode));
            long eventIds = requests.stream().map(RequestRecord::eventId).filter(value -> value != null).distinct().count();
            Double deliveryRatio = summary.ledgerEntries() == null || eventIds == 0
                    ? null
                    : summary.ledgerEntries() / (double) eventIds;
            rows.add(List.of(
                    summary.scenarioId(),
                    Formatters.text(consumerMode),
                    Formatters.text(consumerFaultMode),
                    Formatters.integer(eventIds),
                    Formatters.integer(summary.ledgerEntries()),
                    Formatters.integer(summary.duplicateLedgerEffects()),
                    Formatters.decimal(deliveryRatio)));
        }
        return new GeneratedTable("kafka_delivery_summary", List.of(
                "scenario_id", "consumer_mode", "consumer_fault_mode", "event_ids_observed",
                "ledger_entries", "duplicate_ledger_effects", "ledger_to_event_id_ratio"), rows);
    }

    private GeneratedTable requestDistribution(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> requestsByScenario) {
        List<List<String>> rows = new ArrayList<>();
        for (ScenarioSummaryRecord summary : data.scenarios()) {
            List<RequestRecord> requests = requestsByScenario.getOrDefault(summary.scenarioId(), List.of());
            Map<String, Long> counts = new TreeMap<>();
            for (RequestRecord request : requests) {
                counts.merge(request.httpStatus() + "|" + request.success(), 1L, Long::sum);
            }
            for (Map.Entry<String, Long> entry : counts.entrySet()) {
                String[] parts = entry.getKey().split("\\|", -1);
                double percent = requests.isEmpty() ? 0.0 : entry.getValue() / (double) requests.size();
                rows.add(List.of(
                        summary.scenarioId(),
                        parts[0],
                        parts[1],
                        Formatters.integer(entry.getValue()),
                        Formatters.decimal(percent)));
            }
        }
        return new GeneratedTable("request_distribution", List.of(
                "scenario_id", "http_status", "success", "request_count", "scenario_fraction"), rows);
    }

    private GeneratedTable iterationSummary(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> requestsByScenario) {
        List<List<String>> rows = new ArrayList<>();
        for (ScenarioSummaryRecord summary : data.scenarios()) {
            Map<Integer, List<RequestRecord>> byIteration = requestsByScenario
                    .getOrDefault(summary.scenarioId(), List.of())
                    .stream()
                    .collect(Collectors.groupingBy(RequestRecord::iteration, TreeMap::new, Collectors.toList()));
            for (Map.Entry<Integer, List<RequestRecord>> entry : byIteration.entrySet()) {
                List<RequestRecord> requests = entry.getValue();
                StatSummary stats = Stats.summarizeLongs(requests.stream().map(RequestRecord::latencyMs).toList());
                long successful = requests.stream().filter(RequestRecord::success).count();
                double successRate = requests.isEmpty() ? 0.0 : successful / (double) requests.size();
                rows.add(List.of(
                        summary.scenarioId(),
                        Formatters.integer(entry.getKey()),
                        Formatters.integer(requests.size()),
                        Formatters.decimal(successRate),
                        Formatters.decimal(stats.mean()),
                        Formatters.decimal(stats.median()),
                        Formatters.decimal(stats.p95()),
                        Formatters.integer(stats.max())));
            }
        }
        return new GeneratedTable("iteration_summary", List.of(
                "scenario_id", "iteration", "request_count", "success_rate",
                "mean_latency_ms", "median_latency_ms", "p95_latency_ms", "maximum_latency_ms"), rows);
    }

    private Map<String, List<RequestRecord>> requestsByScenario(List<RequestRecord> requests) {
        return requests.stream()
                .collect(Collectors.groupingBy(RequestRecord::scenarioId, TreeMap::new, Collectors.toList()));
    }

    private ScenarioConfig configFor(ExperimentDataset data, String scenarioId) {
        ScenarioConfig config = data.metadata().scenarios().get(scenarioId);
        return config == null ? ScenarioConfig.empty(scenarioId) : config;
    }

    private String firstFromRequests(List<RequestRecord> requests, Function<RequestRecord, String> field) {
        return requests.stream()
                .map(field)
                .filter(value -> value != null && !value.isBlank())
                .findFirst()
                .orElse(null);
    }

    private String firstNonBlank(String left, String right) {
        return left == null || left.isBlank() ? right : left;
    }

    private RetryStats retryStats(List<RequestRecord> requests) {
        long coverage = 0;
        long sum = 0;
        Integer max = null;
        for (RequestRecord request : requests) {
            if (request.retryCount() == null) {
                continue;
            }
            coverage++;
            sum += request.retryCount();
            max = max == null ? request.retryCount() : Math.max(max, request.retryCount());
        }
        Double mean = coverage == 0 ? null : sum / (double) coverage;
        return new RetryStats(coverage, coverage == 0 ? null : sum, mean, max);
    }

    private String dominantErrorType(List<RequestRecord> requests, List<FailureRecord> failures) {
        Map<String, Long> counts = new TreeMap<>();
        for (RequestRecord request : requests) {
            if (request.errorType() != null) {
                counts.merge(request.errorType(), 1L, Long::sum);
            } else if (!request.success() || request.httpStatus() == 0 || request.httpStatus() >= 400) {
                counts.merge("HTTP_" + request.httpStatus(), 1L, Long::sum);
            }
        }
        for (FailureRecord failure : failures) {
            counts.merge(failure.errorType(), 1L, Long::sum);
        }
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse("");
    }

    static Map<String, Double> throughputByScenario(List<RequestRecord> requests) {
        Map<String, List<RequestRecord>> grouped = requests.stream()
                .collect(Collectors.groupingBy(RequestRecord::scenarioId, TreeMap::new, Collectors.toList()));
        Map<String, Double> throughput = new LinkedHashMap<>();
        grouped.forEach((scenarioId, scenarioRequests) -> {
            Instant start = scenarioRequests.stream().map(RequestRecord::startTime).min(Instant::compareTo).orElse(null);
            Instant end = scenarioRequests.stream().map(RequestRecord::endTime).max(Instant::compareTo).orElse(null);
            if (start == null || end == null || !end.isAfter(start)) {
                throughput.put(scenarioId, 0.0);
            } else {
                double seconds = Duration.between(start, end).toMillis() / 1000.0;
                throughput.put(scenarioId, scenarioRequests.size() / seconds);
            }
        });
        return throughput;
    }

    private record RetryStats(Long retryCountCoverage, Long retryCountSum, Double meanRetryCount, Integer maxRetryCount) {
    }
}
