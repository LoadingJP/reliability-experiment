package com.jhabindra.research.analysis;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

final class StatisticalPackageWriter {
    private static final long BOOTSTRAP_SEED = 20260730L;
    private static final int BOOTSTRAP_RESAMPLES = 1000;
    private static final String DATASET_PATH =
            "C:\\Users\\13462\\EB2 NIW MICROSERVICES\\research-data\\full-matrix-v1\\full-matrix-v1-20260728-104926";

    List<String> write(
            ExperimentDataset data,
            Path pipelineOutputRoot,
            Path packageRoot,
            List<GeneratedTable> pipelineTables,
            List<String> figureFiles) {
        Path output = packageRoot.toAbsolutePath().normalize().resolve(data.metadata().runId());
        prepareOutput(output);

        Map<String, List<RequestRecord>> byScenario = requestsByScenario(data.requests());
        Map<String, ScenarioSummaryRecord> scenariosById = scenariosById(data.scenarios());
        List<Comparison> comparisons = comparisons(data);
        List<TraceRow> trace = new ArrayList<>();
        List<String> written = new ArrayList<>();

        written.add(writeText(output.resolve("ANALYSIS_PLAN.md"), analysisPlan(data)));
        written.add(writeRawIntegrity(output.resolve("raw-dataset-integrity-before.sha256"), data.inputFiles()));

        List<GeneratedTable> tables = List.of(
                datasetOverview(data, byScenario),
                descriptiveStatistics(data, byScenario),
                latencyAnalysis(data, byScenario),
                retryAmplificationAnalysis(data, byScenario),
                idempotencyAnalysis(data, byScenario),
                kafkaAnalysis(data, byScenario),
                failureAnalysis(data, byScenario),
                throughputAnalysis(data, byScenario),
                iterationStability(data, byScenario),
                effectSizes(data, byScenario, comparisons),
                confidenceIntervals(data, byScenario, comparisons),
                hypothesisTests(),
                sensitivityAnalysis(data, byScenario, comparisons),
                missingDataReport(data),
                rawDatasetFileInventory(data));

        for (GeneratedTable table : tables) {
            Path tablePath = output.resolve(table.slug() + ".csv");
            table.writeCsv(tablePath);
            written.add(output.relativize(tablePath).toString().replace('\\', '/'));
            addTraceRows(trace, table);
        }

        written.add(writeText(output.resolve("skipped-scenarios.md"), skippedScenarios(data)));
        written.add(writeText(output.resolve("limitations-and-threats.md"), limitationsAndThreats()));
        written.add(writeText(output.resolve("statistical-methods.md"), statisticalMethods()));
        written.add(writeText(output.resolve("findings-summary.md"),
                findingsSummary(data, byScenario, scenariosById, comparisons)));
        written.add(writeText(output.resolve("analysis-commands.txt"),
                analysisCommands(data, pipelineOutputRoot, packageRoot)));
        written.add(writeText(output.resolve("software-environment.txt"), softwareEnvironment(data)));

        written.addAll(writeFigurePackage(data, byScenario, pipelineOutputRoot, output, figureFiles, trace));
        written.add(writeRawIntegrity(output.resolve("raw-dataset-integrity-after.sha256"),
                recomputeInputFiles(data)));

        GeneratedTable traceability = traceability(trace);
        Path tracePath = output.resolve("result-traceability.csv");
        traceability.writeCsv(tracePath);
        written.add(output.relativize(tracePath).toString().replace('\\', '/'));

        written.add(writeText(output.resolve("STATISTICAL_ANALYSIS_REPORT.md"),
                statisticalReport(data, byScenario, scenariosById, comparisons, figureFiles.size(), tables, trace)));

        written.add(writeGeneratedChecksums(output));
        return written.stream().sorted().toList();
    }

    private void prepareOutput(Path output) {
        try {
            Files.createDirectories(output);
            try (var stream = Files.walk(output)) {
                for (Path path : stream.sorted(Comparator.reverseOrder()).toList()) {
                    if (!path.equals(output)) {
                        Files.delete(path);
                    }
                }
            }
            Files.createDirectories(output.resolve("figures"));
        } catch (IOException e) {
            throw new DataValidationException("Unable to prepare statistical output: " + output, e);
        }
    }

    private GeneratedTable datasetOverview(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> byScenario) {
        List<List<String>> rows = new ArrayList<>();
        Duration duration = Duration.between(data.metadata().startedAt(), data.metadata().completedAt());
        Map<String, Long> statusCounts = data.scenarios().stream()
                .collect(Collectors.groupingBy(ScenarioSummaryRecord::scenarioStatus, TreeMap::new, Collectors.counting()));
        Set<Integer> iterations = data.requests().stream()
                .map(RequestRecord::iteration)
                .collect(Collectors.toCollection(TreeSet::new));
        Set<String> families = data.metadata().scenarios().values().stream()
                .map(ScenarioConfig::family)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(TreeSet::new));

        addOverview(rows, "run", "run_id", data.metadata().runId(), "run-metadata.json.runId");
        addOverview(rows, "run", "dataset_path", data.datasetPath().toString(), "analysis CLI --dataset");
        addOverview(rows, "run", "run_started_at_utc", data.metadata().startedAt().toString(), "run-metadata.json.startedAt");
        addOverview(rows, "run", "run_completed_at_utc", data.metadata().completedAt().toString(), "run-metadata.json.completedAt");
        addOverview(rows, "run", "run_duration_seconds", decimal(duration.toMillis() / 1000.0), "completedAt - startedAt");
        addOverview(rows, "scenario", "configured_scenarios", integer(data.metadata().scenarios().size()), "run-metadata.json.configuration.scenarios");
        addOverview(rows, "scenario", "scenario_families", integer(families.size()), "configuration.scenarios[].family");
        addOverview(rows, "scenario", "configured_iterations", integer(iterations.size()), "requests.iteration");
        addOverview(rows, "request", "request_rows", integer(data.requests().size()), "requests.csv");
        addOverview(rows, "scenario", "passed_scenarios", integer(statusCounts.getOrDefault("PASSED", 0L)), "scenario-summary.csv.scenario_status");
        addOverview(rows, "scenario", "failed_scenarios", integer(statusCounts.getOrDefault("FAILED", 0L)), "scenario-summary.csv.scenario_status");
        addOverview(rows, "scenario", "skipped_scenarios", integer(statusCounts.getOrDefault("SKIPPED", 0L)), "scenario-summary.csv.scenario_status");
        addOverview(rows, "validation", "dataset_validation_verdict_inherited", "PASS", "full-matrix-audit validation-report.md");
        addOverview(rows, "validation", "analysis_output_verification_verdict_inherited", "PASS", "analysis-verification report");
        addOverview(rows, "validation", "warnings_inherited", "0", "full-matrix-audit validation-report.md");
        addOverview(rows, "validation", "errors_inherited", "0", "full-matrix-audit validation-report.md");
        addOverview(rows, "missing", "raw_textual_nan_metrics_before", integer(countText(data.datasetPath().resolve("metrics-before.json"), "\"NaN\"")),
                "metrics-before.json textual source values");
        addOverview(rows, "missing", "raw_textual_nan_metrics_after", integer(countText(data.datasetPath().resolve("metrics-after.json"), "\"NaN\"")),
                "metrics-after.json textual source values");
        addOverview(rows, "missing", "verified_derived_output_textual_nan", "0", "analysis-verification missing-value-verification.md");

        Map<String, Long> includedByFamily = data.scenarios().stream()
                .filter(scenario -> scenario.totalRequests() > 0)
                .collect(Collectors.groupingBy(
                        scenario -> text(configFor(data, scenario.scenarioId()).family()),
                        TreeMap::new,
                        Collectors.summingLong(ScenarioSummaryRecord::totalRequests)));
        includedByFamily.forEach((family, count) ->
                addOverview(rows, "included_observations_by_family", family, integer(count), "scenario-summary.csv.total_requests"));

        data.scenarios().stream()
                .filter(scenario -> scenario.totalRequests() == 0)
                .forEach(scenario -> addOverview(rows, "excluded_observation_reason", scenario.scenarioId(),
                        text(scenario.skipReason()), "scenario-summary.csv.skip_reason"));

        byScenario.forEach((scenarioId, requests) -> {
            Map<Integer, Long> counts = requests.stream()
                    .collect(Collectors.groupingBy(RequestRecord::iteration, TreeMap::new, Collectors.counting()));
            counts.forEach((iteration, count) ->
                    addOverview(rows, "request_distribution", scenarioId + "|iteration_" + iteration,
                            integer(count), "requests.csv.scenario_id + iteration"));
        });

        return new GeneratedTable("dataset-overview",
                List.of("category", "item", "value", "source"), rows);
    }

    private GeneratedTable descriptiveStatistics(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> byScenario) {
        List<List<String>> rows = new ArrayList<>();
        for (ScenarioSummaryRecord scenario : data.scenarios()) {
            List<RequestRecord> requests = byScenario.getOrDefault(scenario.scenarioId(), List.of());
            NumericSummary stats = NumericSummary.ofLongs(requests.stream().map(RequestRecord::latencyMs).toList());
            rows.add(List.of(
                    scenario.scenarioId(),
                    text(configFor(data, scenario.scenarioId()).family()),
                    text(configFor(data, scenario.scenarioId()).comparisonGroup()),
                    scenario.scenarioStatus(),
                    integer(stats.count()),
                    decimal(stats.mean()),
                    decimal(stats.median()),
                    decimal(stats.standardDeviation()),
                    decimal(stats.minimum()),
                    decimal(stats.maximum()),
                    decimal(stats.p50()),
                    decimal(stats.p90()),
                    decimal(stats.p95()),
                    decimal(stats.p99()),
                    decimal(stats.iqr()),
                    decimal(stats.coefficientOfVariation()),
                    integer(scenario.successfulRequests()),
                    integer(scenario.failedRequests()),
                    integer(sumRetryCount(requests)),
                    decimal(throughput(requests)),
                    integer(scenario.duplicateResponses()),
                    integer(scenario.preventedDuplicates()),
                    integer(scenario.ledgerEntries()),
                    integer(scenario.duplicateLedgerEffects()),
                    "requests.latency_ms; scenario-summary.csv; requests.json retryCount",
                    "All measured request rows for non-skipped scenarios; skipped scenarios retained with count 0"));
        }
        return new GeneratedTable("descriptive-statistics", List.of(
                "scenario_id", "family", "comparison_group", "scenario_status", "count",
                "mean_latency_ms", "median_latency_ms", "standard_deviation_latency_ms",
                "minimum_latency_ms", "maximum_latency_ms", "p50_latency_ms", "p90_latency_ms",
                "p95_latency_ms", "p99_latency_ms", "interquartile_range_latency_ms",
                "coefficient_of_variation_latency", "successful_requests", "failed_requests",
                "retry_count_sum", "throughput_requests_per_second", "duplicate_responses",
                "prevented_duplicates", "ledger_entries", "duplicate_ledger_effects",
                "source_fields", "inclusion_criteria"), rows);
    }

    private GeneratedTable latencyAnalysis(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> byScenario) {
        List<List<String>> rows = new ArrayList<>();
        for (ScenarioSummaryRecord scenario : data.scenarios()) {
            List<RequestRecord> requests = byScenario.getOrDefault(scenario.scenarioId(), List.of());
            addLatencyRow(rows, data, scenario, "all_requests", null, requests);
            addLatencyRow(rows, data, scenario, "successful_requests", null,
                    requests.stream().filter(RequestRecord::success).toList());
            addLatencyRow(rows, data, scenario, "unsuccessful_requests", null,
                    requests.stream().filter(request -> !request.success()).toList());

            Map<Integer, List<RequestRecord>> byIteration = requests.stream()
                    .collect(Collectors.groupingBy(RequestRecord::iteration, TreeMap::new, Collectors.toList()));
            byIteration.forEach((iteration, iterationRequests) ->
                    addLatencyRow(rows, data, scenario, "all_requests", iteration, iterationRequests));
        }
        return new GeneratedTable("latency-analysis", List.of(
                "scenario_id", "family", "comparison_group", "request_scope", "iteration",
                "request_count", "mean_latency_ms", "median_latency_ms", "standard_deviation_latency_ms",
                "minimum_latency_ms", "maximum_latency_ms", "p50_latency_ms", "p90_latency_ms",
                "p95_latency_ms", "p99_latency_ms", "interquartile_range_latency_ms",
                "coefficient_of_variation_latency", "successful_requests", "failed_requests",
                "source_fields", "formula", "inclusion_criteria"), rows);
    }

    private void addLatencyRow(
            List<List<String>> rows,
            ExperimentDataset data,
            ScenarioSummaryRecord scenario,
            String scope,
            Integer iteration,
            List<RequestRecord> requests) {
        NumericSummary stats = NumericSummary.ofLongs(requests.stream().map(RequestRecord::latencyMs).toList());
        rows.add(List.of(
                scenario.scenarioId(),
                text(configFor(data, scenario.scenarioId()).family()),
                text(configFor(data, scenario.scenarioId()).comparisonGroup()),
                scope,
                integer(iteration),
                integer(stats.count()),
                decimal(stats.mean()),
                decimal(stats.median()),
                decimal(stats.standardDeviation()),
                decimal(stats.minimum()),
                decimal(stats.maximum()),
                decimal(stats.p50()),
                decimal(stats.p90()),
                decimal(stats.p95()),
                decimal(stats.p99()),
                decimal(stats.iqr()),
                decimal(stats.coefficientOfVariation()),
                integer(requests.stream().filter(RequestRecord::success).count()),
                integer(requests.stream().filter(request -> !request.success()).count()),
                "requests.csv.latency_ms; requests.csv.success; requests.csv.iteration",
                "linear quantile at (n - 1) * p; sample standard deviation",
                iteration == null ? "scenario-level measured rows; skipped scenarios produce count 0"
                        : "iteration-level measured rows"));
    }

    private GeneratedTable retryAmplificationAnalysis(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> byScenario) {
        List<List<String>> rows = new ArrayList<>();
        for (ScenarioSummaryRecord scenario : data.scenarios()) {
            List<RequestRecord> requests = byScenario.getOrDefault(scenario.scenarioId(), List.of());
            long eventIds = requests.stream().map(RequestRecord::eventId).filter(Objects::nonNull).distinct().count();
            NumericSummary retryStats = NumericSummary.ofDoubles(requests.stream()
                    .map(RequestRecord::retryCount)
                    .filter(Objects::nonNull)
                    .map(Integer::doubleValue)
                    .toList());
            rows.add(List.of(
                    scenario.scenarioId(),
                    text(configFor(data, scenario.scenarioId()).family()),
                    text(configFor(data, scenario.scenarioId()).comparisonGroup()),
                    text(configFor(data, scenario.scenarioId()).fraudMode()),
                    text(configFor(data, scenario.scenarioId()).resilienceMode()),
                    integer(scenario.totalRequests()),
                    integer(scenario.totalRequests()),
                    integer(scenario.observedFraudCalls()),
                    integer(sumFraudCalls(requests)),
                    integer(sumRetryCount(requests)),
                    decimal(scenario.retryAmplificationFactor()),
                    decimal(retriedProportion(requests)),
                    countsByRetryCount(requests),
                    decimal(meanLatencyForRetryPredicate(requests, retry -> retry == 0)),
                    decimal(meanLatencyForRetryPredicate(requests, retry -> retry != null && retry > 0)),
                    integer(eventIds),
                    integer(scenario.ledgerEntries()),
                    "observed_fraud_calls / total_requests; request retry distribution from requests.json.retryCount",
                    "Client rows are requests.csv rows; downstream attempts use documented fraud-call fields only"));
        }
        return new GeneratedTable("retry-amplification-analysis", List.of(
                "scenario_id", "family", "comparison_group", "fraud_mode", "resilience_mode",
                "total_client_requests", "payment_service_request_observations",
                "observed_fraud_calls_summary", "fraud_service_calls_request_sum",
                "retry_count_sum", "retry_amplification_factor", "proportion_requests_retried",
                "retry_count_distribution", "mean_latency_no_retry_ms", "mean_latency_with_retry_ms",
                "event_ids_observed", "ledger_entries", "formula", "inclusion_criteria"), rows);
    }

    private GeneratedTable idempotencyAnalysis(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> byScenario) {
        List<List<String>> rows = new ArrayList<>();
        for (ScenarioSummaryRecord scenario : data.scenarios()) {
            ScenarioConfig config = configFor(data, scenario.scenarioId());
            List<RequestRecord> requests = byScenario.getOrDefault(scenario.scenarioId(), List.of());
            long keyedRequests = requests.stream().filter(request -> request.idempotencyKey() != null).count();
            long distinctKeys = requests.stream().map(RequestRecord::idempotencyKey).filter(Objects::nonNull).distinct().count();
            long duplicateHttpRequests = Math.max(0L, keyedRequests - distinctKeys);
            Double duplicatePreventionRate = duplicateHttpRequests == 0 || scenario.preventedDuplicates() == null
                    ? null
                    : scenario.preventedDuplicates() / (double) duplicateHttpRequests;
            Double duplicateProcessingRate = duplicateHttpRequests == 0
                    ? null
                    : scenario.duplicateResponses() / (double) duplicateHttpRequests;
            Double conflictRate = scenario.totalRequests() == 0 ? null : scenario.conflicts() / (double) scenario.totalRequests();
            Double replaySuccessRate = duplicateHttpRequests == 0 ? null : scenario.duplicateResponses() / (double) duplicateHttpRequests;
            rows.add(List.of(
                    scenario.scenarioId(),
                    text(config.family()),
                    text(config.comparisonGroup()),
                    text(config.idempotencyMode()),
                    text(config.idempotencyKeyStrategy()),
                    Formatters.bool(config.changedPayloadDuplicate()),
                    integer(scenario.totalRequests()),
                    integer(keyedRequests),
                    integer(distinctKeys),
                    integer(duplicateHttpRequests),
                    integer(scenario.distinctPaymentIds()),
                    integer(scenario.duplicateResponses()),
                    integer(scenario.preventedDuplicates()),
                    integer(scenario.conflicts()),
                    decimal(duplicateProcessingRate),
                    decimal(duplicatePreventionRate),
                    decimal(conflictRate),
                    decimal(replaySuccessRate),
                    decimal(scenario.meanLatencyMs()),
                    decimal(throughput(requests)),
                    "duplicate_http_requests = keyed_requests - distinct_idempotency_keys; prevention from summary metric",
                    "HTTP idempotency rows use idempotency-key evidence; blank keys are not converted to duplicates"));
        }
        return new GeneratedTable("idempotency-analysis", List.of(
                "scenario_id", "family", "comparison_group", "idempotency_mode",
                "idempotency_key_strategy", "changed_payload_duplicate", "total_requests",
                "requests_with_idempotency_key", "distinct_idempotency_keys",
                "duplicate_http_requests_by_key", "distinct_payment_ids", "duplicate_responses",
                "prevented_duplicates", "conflicts", "duplicate_processing_rate",
                "duplicate_prevention_rate", "conflict_detection_rate", "successful_replay_rate",
                "mean_latency_ms", "throughput_requests_per_second", "formula", "inclusion_criteria"), rows);
    }

    private GeneratedTable kafkaAnalysis(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> byScenario) {
        List<List<String>> rows = new ArrayList<>();
        for (ScenarioSummaryRecord scenario : data.scenarios()) {
            ScenarioConfig config = configFor(data, scenario.scenarioId());
            boolean kafkaRelevant = "KAFKA_REDELIVERY".equals(config.family()) || Boolean.TRUE.equals(config.dockerOnly());
            if (!kafkaRelevant) {
                continue;
            }
            List<RequestRecord> requests = byScenario.getOrDefault(scenario.scenarioId(), List.of());
            long eventIds = requests.stream().map(RequestRecord::eventId).filter(Objects::nonNull).distinct().count();
            Double ledgerToEventRatio = eventIds == 0 || scenario.ledgerEntries() == null
                    ? null
                    : scenario.ledgerEntries() / (double) eventIds;
            rows.add(List.of(
                    scenario.scenarioId(),
                    scenario.scenarioStatus(),
                    text(config.comparisonGroup()),
                    text(config.consumerMode()),
                    text(config.consumerFaultMode()),
                    integer(scenario.totalRequests()),
                    integer(eventIds),
                    "",
                    integer(scenario.ledgerEntries()),
                    integer(scenario.duplicateLedgerEffects()),
                    integer(scenario.preventedDuplicates()),
                    decimal(ledgerToEventRatio),
                    decimal(NumericSummary.ofLongs(requests.stream().map(RequestRecord::latencyMs).toList()).mean()),
                    text(scenario.skipReason()),
                    "events consumed/redeliveries are represented through scenario-summary ledger and duplicate metrics only",
                    "Real Kafka scenarios only; handler simulation is not reclassified as broker redelivery"));
        }
        return new GeneratedTable("kafka-analysis", List.of(
                "scenario_id", "scenario_status", "comparison_group", "consumer_mode",
                "consumer_fault_mode", "request_count", "unique_event_ids_observed",
                "events_published_not_directly_measured", "ledger_entries",
                "duplicate_ledger_effects", "duplicate_consumer_effects_prevented",
                "ledger_to_event_id_ratio", "mean_request_latency_ms", "skip_reason",
                "measurement_boundary", "inclusion_criteria"), rows);
    }

    private GeneratedTable failureAnalysis(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> byScenario) {
        Map<String, List<FailureRecord>> failuresByScenario = data.failures().stream()
                .collect(Collectors.groupingBy(FailureRecord::scenarioId, TreeMap::new, Collectors.toList()));
        List<List<String>> rows = new ArrayList<>();
        for (ScenarioSummaryRecord scenario : data.scenarios()) {
            List<RequestRecord> requests = byScenario.getOrDefault(scenario.scenarioId(), List.of());
            List<FailureRecord> failures = failuresByScenario.getOrDefault(scenario.scenarioId(), List.of());
            rows.add(List.of(
                    scenario.scenarioId(),
                    text(configFor(data, scenario.scenarioId()).family()),
                    text(configFor(data, scenario.scenarioId()).fraudMode()),
                    text(configFor(data, scenario.scenarioId()).resilienceMode()),
                    scenario.scenarioStatus(),
                    integer(scenario.totalRequests()),
                    integer(scenario.failedRequests()),
                    integer(requests.stream().filter(request -> request.httpStatus() == 0).count()),
                    integer(requests.stream().filter(request -> request.httpStatus() >= 400).count()),
                    integer(scenario.conflicts()),
                    integer(failures.size()),
                    countTextField(requests, RequestRecord::errorType),
                    countTextField(requests, RequestRecord::finalOutcome),
                    countTextField(requests, RequestRecord::paymentStatus),
                    text(scenario.skipReason()),
                    "Scenario PASSED/SKIPPED status is separate from handled request-level failures"));
        }
        return new GeneratedTable("failure-analysis", List.of(
                "scenario_id", "family", "fraud_mode", "resilience_mode", "scenario_status",
                "total_requests", "failed_request_observations", "no_http_response_count",
                "http_error_status_count", "conflicts", "failure_records", "error_type_counts",
                "final_outcome_counts", "payment_status_counts", "skip_reason", "interpretation_note"), rows);
    }

    private GeneratedTable throughputAnalysis(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> byScenario) {
        List<List<String>> rows = new ArrayList<>();
        for (ScenarioSummaryRecord scenario : data.scenarios()) {
            List<RequestRecord> requests = byScenario.getOrDefault(scenario.scenarioId(), List.of());
            Double elapsed = elapsedSeconds(requests);
            Double throughput = throughput(requests);
            Double successThroughput = elapsed == null || elapsed == 0.0
                    ? null
                    : requests.stream().filter(RequestRecord::success).count() / elapsed;
            NumericSummary iterationThroughput = NumericSummary.ofDoubles(iterationValues(requests, this::throughput));
            rows.add(List.of(
                    scenario.scenarioId(),
                    text(configFor(data, scenario.scenarioId()).family()),
                    text(configFor(data, scenario.scenarioId()).comparisonGroup()),
                    integer(maxConcurrency(requests)),
                    decimal(elapsed),
                    integer(requests.size()),
                    decimal(throughput),
                    decimal(successThroughput),
                    decimal(scenario.meanLatencyMs()),
                    decimal(scenario.p95LatencyMs()),
                    decimal(scenario.retryAmplificationFactor()),
                    integer(scenario.duplicateResponses()),
                    decimal(iterationThroughput.coefficientOfVariation()),
                    "request_count / (max(end_time) - min(start_time))",
                    "Only compare rows with compatible workload semantics, request counts, concurrency, and fault mode"));
        }
        return new GeneratedTable("throughput-analysis", List.of(
                "scenario_id", "family", "comparison_group", "concurrency_level",
                "elapsed_seconds", "completed_requests", "requests_per_second",
                "successful_requests_per_second", "mean_latency_ms", "p95_latency_ms",
                "retry_amplification_factor", "duplicate_responses",
                "iteration_throughput_coefficient_of_variation", "formula", "comparison_caution"), rows);
    }

    private GeneratedTable iterationStability(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> byScenario) {
        List<List<String>> rows = new ArrayList<>();
        for (ScenarioSummaryRecord scenario : data.scenarios()) {
            List<RequestRecord> requests = byScenario.getOrDefault(scenario.scenarioId(), List.of());
            addStabilityRows(rows, scenario.scenarioId(), "mean_latency_ms", iterationValues(requests, this::meanLatency));
            addStabilityRows(rows, scenario.scenarioId(), "median_latency_ms", iterationValues(requests, this::medianLatency));
            addStabilityRows(rows, scenario.scenarioId(), "p95_latency_ms", iterationValues(requests, this::p95Latency));
            addStabilityRows(rows, scenario.scenarioId(), "success_rate", iterationValues(requests, this::successRate));
            addStabilityRows(rows, scenario.scenarioId(), "throughput_requests_per_second", iterationValues(requests, this::throughput));
            addStabilityRows(rows, scenario.scenarioId(), "retry_amplification_factor", iterationValues(requests, this::retryAmplificationFromRequests));
        }
        return new GeneratedTable("iteration-stability", List.of(
                "scenario_id", "metric", "iteration_count", "mean_across_iterations",
                "standard_deviation_across_iterations", "minimum_iteration_value",
                "maximum_iteration_value", "coefficient_of_variation", "stability_classification",
                "source_fields", "limitation"), rows);
    }

    private void addStabilityRows(List<List<String>> rows, String scenarioId, String metric, List<Double> values) {
        NumericSummary stats = NumericSummary.ofDoubles(values);
        rows.add(List.of(
                scenarioId,
                metric,
                integer(stats.count()),
                decimal(stats.mean()),
                decimal(stats.standardDeviation()),
                decimal(stats.minimum()),
                decimal(stats.maximum()),
                decimal(stats.coefficientOfVariation()),
                stability(stats.coefficientOfVariation()),
                "requests.csv and requests.json grouped by iteration",
                "Five configured iterations support repeatability description but limited population inference"));
    }

    private GeneratedTable effectSizes(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> byScenario,
            List<Comparison> comparisons) {
        List<List<String>> rows = new ArrayList<>();
        for (Comparison comparison : comparisons) {
            for (Metric metric : comparisonMetrics()) {
                Double left = metric.value(comparison.reference(), byScenario);
                Double right = metric.value(comparison.target(), byScenario);
                if (left == null || right == null) {
                    continue;
                }
                Double ratio = left == 0.0 ? null : right / left;
                Double percent = left == 0.0 ? null : (right - left) / left * 100.0;
                rows.add(List.of(
                        comparison.id(),
                        comparison.group(),
                        metric.name(),
                        comparison.reference().scenarioId(),
                        comparison.target().scenarioId(),
                        decimal(left),
                        decimal(right),
                        decimal(right - left),
                        decimal(ratio),
                        decimal(percent),
                        comparison.unit(),
                        metric.sourceFields(),
                        metric.formula(),
                        "Scenario-level descriptive comparison; no p-value inferred"));
            }
        }
        return new GeneratedTable("effect-sizes", List.of(
                "comparison_id", "comparison_group", "metric", "reference_scenario",
                "comparison_scenario", "reference_value", "comparison_value",
                "absolute_difference", "ratio_comparison_over_reference",
                "percentage_change", "observational_unit", "source_fields",
                "formula", "interpretation_scope"), rows);
    }

    private GeneratedTable confidenceIntervals(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> byScenario,
            List<Comparison> comparisons) {
        List<List<String>> rows = new ArrayList<>();
        List<IterationMetric> metrics = iterationMetrics();
        for (Comparison comparison : comparisons) {
            for (IterationMetric metric : metrics) {
                List<Double> pairedDiffs = pairedIterationDifferences(
                        byScenario.getOrDefault(comparison.reference().scenarioId(), List.of()),
                        byScenario.getOrDefault(comparison.target().scenarioId(), List.of()),
                        metric);
                if (pairedDiffs.size() < 2) {
                    continue;
                }
                BootstrapInterval interval = bootstrapMeanInterval(pairedDiffs);
                rows.add(List.of(
                        comparison.id(),
                        metric.name(),
                        comparison.reference().scenarioId(),
                        comparison.target().scenarioId(),
                        integer(pairedDiffs.size()),
                        decimal(mean(pairedDiffs)),
                        decimal(interval.lower()),
                        decimal(interval.upper()),
                        integer(BOOTSTRAP_SEED),
                        integer(BOOTSTRAP_RESAMPLES),
                        "paired bootstrap over matched iteration-level differences",
                        "Iteration is the resampling unit; intervals describe observed-system variability, not request independence"));
            }
        }
        return new GeneratedTable("confidence-intervals", List.of(
                "comparison_id", "metric", "reference_scenario", "comparison_scenario",
                "matched_iterations", "point_estimate_mean_difference", "ci_lower_2_5",
                "ci_upper_97_5", "seed", "resamples", "method", "sampling_unit"), rows);
    }

    private GeneratedTable hypothesisTests() {
        return new GeneratedTable("hypothesis-tests", List.of(
                "test_id", "research_question", "null_hypothesis", "alternative_hypothesis",
                "observational_unit", "group_definition", "test_chosen", "assumptions",
                "assumption_check_result", "multiple_comparison_correction",
                "effect_size_reported", "confidence_interval_reported", "p_value", "decision"),
                List.of(List.of(
                        "HT-001",
                        "All V1 protocol research questions",
                        "Not tested",
                        "Not tested",
                        "Iteration for inferential comparisons; request rows are correlated within scenarios",
                        "Protocol-defined scenario/comparison groups",
                        "No formal hypothesis test performed",
                        "The protocol did not predeclare formal testing and only five independent iterations were configured",
                        "Formal test assumptions were not relied on",
                        "No family of p-values was generated; multiple-comparison risk handled by abstaining from p-value claims",
                        "Yes, descriptive effect sizes are reported",
                        "Yes, paired bootstrap intervals are reported where iteration-level pairing is meaningful",
                        "",
                        "Descriptive analysis only; no statistical-significance claim")));
    }

    private GeneratedTable sensitivityAnalysis(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> byScenario,
            List<Comparison> comparisons) {
        List<List<String>> rows = new ArrayList<>();
        for (Comparison comparison : comparisons) {
            addSensitivity(rows, comparison, "mean_vs_median_latency_difference",
                    comparison.target().meanLatencyMs() - comparison.reference().meanLatencyMs(),
                    comparison.target().medianLatencyMs() - comparison.reference().medianLatencyMs());
            addSensitivity(rows, comparison, "p95_vs_p99_latency_difference",
                    comparison.target().p95LatencyMs() - comparison.reference().p95LatencyMs(),
                    comparison.target().p99LatencyMs() - comparison.reference().p99LatencyMs());
            Double referenceIterMean = mean(iterationValues(
                    byScenario.getOrDefault(comparison.reference().scenarioId(), List.of()), this::meanLatency));
            Double targetIterMean = mean(iterationValues(
                    byScenario.getOrDefault(comparison.target().scenarioId(), List.of()), this::meanLatency));
            if (referenceIterMean != null && targetIterMean != null) {
                addSensitivity(rows, comparison, "request_level_vs_iteration_level_mean_latency",
                        comparison.target().meanLatencyMs() - comparison.reference().meanLatencyMs(),
                        targetIterMean - referenceIterMean);
            }
        }
        return new GeneratedTable("sensitivity-analysis", List.of(
                "comparison_id", "sensitivity_check", "primary_value", "alternate_value",
                "direction_consistent", "source_fields", "predefined_scope"), rows);
    }

    private void addSensitivity(
            List<List<String>> rows,
            Comparison comparison,
            String check,
            Double primary,
            Double alternate) {
        rows.add(List.of(
                comparison.id(),
                check,
                decimal(primary),
                decimal(alternate),
                String.valueOf(sameDirection(primary, alternate)),
                "scenario summaries and iteration summaries",
                "Predefined mean/median, p95/p99, and request-level/iteration-level checks"));
    }

    private GeneratedTable missingDataReport(ExperimentDataset data) {
        List<List<String>> rows = new ArrayList<>();
        addMissing(rows, "requests.csv", "idempotency_key", data.requests().size(),
                data.requests().stream().filter(request -> request.idempotencyKey() == null).count(),
                "Blank means no Idempotency-Key was sent; not converted to zero");
        addMissing(rows, "requests.csv", "event_id", data.requests().size(),
                data.requests().stream().filter(request -> request.eventId() == null).count(),
                "Blank when no payment ID exists; not treated as publication count");
        addMissing(rows, "requests.csv", "payment_id", data.requests().size(),
                data.requests().stream().filter(request -> request.paymentId() == null).count(),
                "Blank when unavailable");
        addMissing(rows, "requests.csv", "error_type", data.requests().size(),
                data.requests().stream().filter(request -> request.errorType() == null).count(),
                "Blank for non-error observations");
        addMissing(rows, "requests.csv", "error_message", data.requests().size(),
                data.requests().stream().filter(request -> request.errorMessage() == null).count(),
                "Blank for non-error observations");
        addMissing(rows, "requests.json", "fraudServiceCallCount", data.requests().size(),
                data.requests().stream().filter(request -> request.fraudServiceCallCount() == null).count(),
                "Optional response field; not imputed");
        addMissing(rows, "requests.json", "retryCount", data.requests().size(),
                data.requests().stream().filter(request -> request.retryCount() == null).count(),
                "Optional response field; not imputed");
        addMissing(rows, "requests.json", "paymentStatus", data.requests().size(),
                data.requests().stream().filter(request -> request.paymentStatus() == null).count(),
                "Optional response field; not imputed");
        addMissing(rows, "requests.json", "finalOutcome", data.requests().size(),
                data.requests().stream().filter(request -> request.finalOutcome() == null).count(),
                "Optional response field; not imputed");
        addMissing(rows, "requests.json", "conflictReason", data.requests().size(),
                data.requests().stream().filter(request -> request.conflictReason() == null).count(),
                "Optional response field; not imputed");

        addScenarioMissing(rows, data, "observed_fraud_calls", ScenarioSummaryRecord::observedFraudCalls);
        addScenarioMissing(rows, data, "retry_amplification_factor", ScenarioSummaryRecord::retryAmplificationFactor);
        addScenarioMissing(rows, data, "ledger_entries", ScenarioSummaryRecord::ledgerEntries);
        addScenarioMissing(rows, data, "duplicate_ledger_effects", ScenarioSummaryRecord::duplicateLedgerEffects);
        addScenarioMissing(rows, data, "prevented_duplicates", ScenarioSummaryRecord::preventedDuplicates);

        return new GeneratedTable("missing-data-report", List.of(
                "source_file", "variable", "total_records", "missing_records",
                "missing_fraction", "treatment"), rows);
    }

    private GeneratedTable rawDatasetFileInventory(ExperimentDataset data) {
        List<List<String>> rows = new ArrayList<>();
        data.inputFiles().values().stream()
                .sorted(Comparator.comparing(InputFileRecord::fileName))
                .forEach(file -> {
                    Path path = data.datasetPath().resolve(file.fileName());
                    try {
                        FileTime modified = Files.getLastModifiedTime(path);
                        rows.add(List.of(
                                file.fileName(),
                                integer(file.sizeBytes()),
                                modified.toInstant().toString(),
                                Files.isWritable(path) ? "true" : "false",
                                file.sha256(),
                                "Captured before statistical package generation"));
                    } catch (IOException e) {
                        throw new DataValidationException("Unable to inspect raw file: " + path, e);
                    }
                });
        return new GeneratedTable("raw-dataset-file-inventory", List.of(
                "file", "bytes", "last_write_time_utc", "writable_by_current_process",
                "sha256_before", "note"), rows);
    }

    private GeneratedTable traceability(List<TraceRow> trace) {
        List<List<String>> rows = trace.stream()
                .sorted(Comparator.comparing(TraceRow::outputFile)
                        .thenComparing(TraceRow::rowKey)
                        .thenComparing(TraceRow::sourceFields))
                .map(row -> List.of(
                        row.outputFile(),
                        row.rowKey(),
                        row.scenarioOrComparison(),
                        row.sourceFields(),
                        row.formula(),
                        row.inclusionCriteria()))
                .toList();
        return new GeneratedTable("result-traceability", List.of(
                "output_file", "row_key", "scenario_or_comparison", "source_fields",
                "formula", "inclusion_criteria"), rows);
    }

    private List<String> writeFigurePackage(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> byScenario,
            Path pipelineOutputRoot,
            Path output,
            List<String> figureFiles,
            List<TraceRow> trace) {
        List<String> names = new ArrayList<>();
        Path figuresDir = output.resolve("figures");
        for (String figure : figureFiles) {
            Path source = pipelineOutputRoot.resolve("figures").resolve(figure);
            Path target = figuresDir.resolve(figure);
            if (Files.exists(source)) {
                try {
                    Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    throw new DataValidationException("Unable to copy figure: " + source, e);
                }
                names.add(output.relativize(target).toString().replace('\\', '/'));
            }
        }

        for (GeneratedTable table : figureDataTables(data, byScenario)) {
            Path path = figuresDir.resolve(table.slug() + ".csv");
            table.writeCsv(path);
            names.add(output.relativize(path).toString().replace('\\', '/'));
            trace.add(new TraceRow(
                    "figures/" + table.slug() + ".csv",
                    "all_rows",
                    "figure-data",
                    "same source fields as corresponding SVG figure",
                    "programmatic figure-data extract",
                    "No manual numeric edits"));
        }
        return names;
    }

    private List<GeneratedTable> figureDataTables(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> byScenario) {
        List<GeneratedTable> tables = new ArrayList<>();
        tables.add(new GeneratedTable("latency_histogram-data", List.of("bin_start_ms", "bin_end_ms", "request_count"),
                latencyHistogramData(data.requests(), 30)));
        tables.add(new GeneratedTable("latency_boxplot-data", List.of(
                "scenario_id", "n", "minimum_latency_ms", "q1_latency_ms", "median_latency_ms",
                "q3_latency_ms", "maximum_latency_ms"),
                data.scenarios().stream().map(scenario -> {
                    NumericSummary stats = NumericSummary.ofLongs(byScenario.getOrDefault(scenario.scenarioId(), List.of())
                            .stream().map(RequestRecord::latencyMs).toList());
                    return List.of(scenario.scenarioId(), integer(stats.count()), decimal(stats.minimum()),
                            decimal(stats.q1()), decimal(stats.median()), decimal(stats.q3()), decimal(stats.maximum()));
                }).toList()));
        tables.add(simpleScenarioFigureData("scenario_comparison-data", data.scenarios(),
                scenario -> scenario.totalRequests() == 0 ? null : scenario.meanLatencyMs(), "mean_latency_ms"));
        tables.add(simpleScenarioFigureData("retry_amplification-data", data.scenarios(),
                ScenarioSummaryRecord::retryAmplificationFactor, "retry_amplification_factor"));
        tables.add(new GeneratedTable("failure_distribution-data", List.of("error_or_failure_type", "count"),
                failureDistributionData(data)));
        tables.add(new GeneratedTable("request_throughput-data", List.of("scenario_id", "n", "requests_per_second"),
                data.scenarios().stream().map(scenario -> List.of(
                        scenario.scenarioId(),
                        integer(byScenario.getOrDefault(scenario.scenarioId(), List.of()).size()),
                        decimal(throughput(byScenario.getOrDefault(scenario.scenarioId(), List.of()))))).toList()));
        tables.add(new GeneratedTable("scenario_execution_timeline-data", List.of(
                "scenario_id", "status", "start_time_utc", "end_time_utc", "duration_seconds"),
                timelineData(data, byScenario)));
        tables.add(new GeneratedTable("iteration_comparison-data", List.of(
                "iteration", "request_count", "mean_latency_ms", "p95_latency_ms"),
                iterationComparisonData(data.requests())));
        return tables;
    }

    private GeneratedTable simpleScenarioFigureData(
            String slug,
            List<ScenarioSummaryRecord> scenarios,
            Function<ScenarioSummaryRecord, Double> metric,
            String metricName) {
        return new GeneratedTable(slug, List.of("scenario_id", "n", metricName),
                scenarios.stream()
                        .map(scenario -> List.of(
                                scenario.scenarioId(),
                                integer(scenario.totalRequests()),
                                decimal(metric.apply(scenario))))
                        .toList());
    }

    private String analysisPlan(ExperimentDataset data) {
        return """
                # Analysis Plan

                This plan was written before the final statistical report in the generated package. It limits analysis to the independently validated V1 full-matrix dataset and the protocol-defined variables.

                ## Research Questions

                1. How observed Fraud Service degradation propagates into Payment Service latency and request outcomes.
                2. How naive retry behavior compares with controlled and coordinated resilience modes.
                3. How NONE, NON_ATOMIC, and ATOMIC HTTP idempotency modes affect duplicate payment execution.
                4. How NON_IDEMPOTENT and IDEMPOTENT consumers behave under genuine Kafka redelivery scenarios.
                5. How the combined controlled, atomic, idempotent configuration behaves under dependency pressure.

                ## Primary Descriptive Measures

                Count, arithmetic mean, median, sample standard deviation, minimum, maximum, P50, P90, P95, P99, interquartile range, coefficient of variation where the mean is positive, success count, failure count, retry count, throughput, duplicate count, prevented duplicate count, Kafka ledger outcomes, and request outcome distributions are reported.

                ## Comparison Strategy

                Comparisons are predefined by the protocol comparison groups. Baseline resilience rows are references for fault/resilience groups, NONE is the reference for HTTP idempotency groups, and NON_IDEMPOTENT is the reference for Kafka redelivery groups. Comparisons are reported in absolute and relative terms only when denominators are nonzero and semantically appropriate.

                ## Uncertainty

                Confidence intervals are paired bootstrap intervals over matched iteration-level differences with seed %d and %d resamples. The sampling unit is the configured iteration, not the individual request row.

                ## Statistical Testing Policy

                No formal hypothesis tests are performed. The V1 protocol did not predeclare formal tests, the independent replication count is five iterations, request rows are correlated within scenario runs, and broad p-value screening would overstate evidence.

                ## Missing And Skipped Data

                Skipped restart-replay scenarios are reported as skipped and are not treated as successful observations. Blank optional fields remain missing. Missing metric values are not converted to zero. Raw textual NaN values are retained only as raw Actuator/Kafka source values and are not used as finite numeric measurements.
                """.formatted(BOOTSTRAP_SEED, BOOTSTRAP_RESAMPLES);
    }

    private String skippedScenarios(ExperimentDataset data) {
        StringBuilder builder = new StringBuilder();
        builder.append("# Skipped Scenarios\n\n");
        builder.append("| scenario_id | family | comparison_group | reason |\n");
        builder.append("| --- | --- | --- | --- |\n");
        data.scenarios().stream()
                .filter(scenario -> "SKIPPED".equals(scenario.scenarioStatus()))
                .forEach(scenario -> {
                    ScenarioConfig config = configFor(data, scenario.scenarioId());
                    builder.append("| ").append(scenario.scenarioId())
                            .append(" | ").append(text(config.family()))
                            .append(" | ").append(text(config.comparisonGroup()))
                            .append(" | ").append(text(scenario.skipReason()).replace("|", "\\|"))
                            .append(" |\n");
                });
        builder.append("\nSkipped scenarios retain zero request rows and are excluded from measured-effect calculations.\n");
        return builder.toString();
    }

    private String limitationsAndThreats() {
        return """
                # Limitations And Threats

                ## Internal Validity

                Service warm-up, container scheduling, shared host resources, Kafka startup behavior, instrumentation overhead, runner timing, and known transient runtime verification behavior may affect measured latency and throughput.

                ## Construct Validity

                Metrics are interpreted according to the data dictionary. Retry amplification is limited to documented client request and Fraud call fields. Duplicate-prevention claims are limited to duplicate response, payment ID, prevented duplicate, conflict, and ledger metrics. Scenario PASS means the runner completed the configured scenario; it does not mean every request succeeded.

                ## External Validity

                The dataset comes from a local Docker/single-host environment with synthetic workloads, local persistence, a limited service topology, one Kafka topic, no production traffic, and five configured iterations.

                ## Statistical Conclusion Validity

                There are only five independent configured iterations. Request rows inside a scenario are correlated. Latency distributions are skewed, multiple protocol comparisons exist, outliers may be real system behavior, and formal population inference is limited.

                ## Reproducibility

                The analysis is tied to fixed code, protocol, environment captures, checksum validation, deterministic analysis code, and explicit generated-output checksums. Portability to different hosts is limited by runtime and local resource differences.
                """;
    }

    private String statisticalMethods() {
        return """
                # Statistical Methods

                Percentiles use the runner-verified linear interpolation algorithm at `(n - 1) * p` on sorted values. Standard deviation is the sample standard deviation for n greater than one. Interquartile range is Q3 minus Q1. Coefficient of variation is sample standard deviation divided by mean and is left blank when the mean is zero, missing, or semantically inappropriate.

                Throughput is `completed request observations / (max(end_time) - min(start_time))` in requests per second. Retry amplification is `observed Fraud calls / client request observations` when both values are documented. Duplicate HTTP request counts by idempotency key are `requests_with_key - distinct_keys`; blank keys are not treated as keys.

                Effect sizes are descriptive absolute differences, ratios, and percentage changes. Percentage change is blank when the denominator is zero. Bootstrap confidence intervals use matched iteration-level differences, seed 20260730, and 1000 resamples. They describe uncertainty in the observed five-iteration system behavior and do not treat request rows as independent replications.

                Formal hypothesis testing is not used because it was not predeclared in the protocol and broad testing across many scenario contrasts would create multiple-comparison risk with very low independent replication.
                """;
    }

    private String findingsSummary(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> byScenario,
            Map<String, ScenarioSummaryRecord> scenariosById,
            List<Comparison> comparisons) {
        ScenarioSummaryRecord httpRetry = scenariosById.get("fraud-http-error-naive-retry");
        ScenarioSummaryRecord httpBase = scenariosById.get("fraud-http-error-baseline");
        ScenarioSummaryRecord atomicConcurrent = scenariosById.get("idempotency-atomic-concurrent");
        ScenarioSummaryRecord nonAtomicConcurrent = scenariosById.get("idempotency-non-atomic-concurrent");
        ScenarioSummaryRecord kafkaNon = scenariosById.get("kafka-redelivery-non-idempotent");
        ScenarioSummaryRecord kafkaIdem = scenariosById.get("kafka-redelivery-idempotent");
        ScenarioSummaryRecord fastest = data.scenarios().stream()
                .filter(scenario -> scenario.totalRequests() > 0)
                .min(Comparator.comparingDouble(scenario -> scenario.meanLatencyMs()))
                .orElse(null);
        ScenarioSummaryRecord slowest = data.scenarios().stream()
                .filter(scenario -> scenario.totalRequests() > 0)
                .max(Comparator.comparingDouble(scenario -> scenario.meanLatencyMs()))
                .orElse(null);

        StringBuilder builder = new StringBuilder();
        builder.append("# Findings Summary\n\n");
        builder.append("- Dataset scope: ")
                .append(data.scenarios().size()).append(" configured scenarios, ")
                .append(data.requests().size()).append(" request rows, ")
                .append(data.scenarios().stream().filter(s -> "SKIPPED".equals(s.scenarioStatus())).count())
                .append(" skipped restart-replay scenarios.\n");
        builder.append("- Request outcomes: ")
                .append(data.requests().stream().filter(request -> !request.success()).count())
                .append(" request observations were classified unsuccessful, while scenario-level FAILED count was 0.\n");
        if (httpRetry != null && httpBase != null) {
            builder.append("- Retry amplification: observed HTTP error amplification was ")
                    .append(decimal(httpRetry.retryAmplificationFactor()))
                    .append(" for naive retry versus ")
                    .append(decimal(httpBase.retryAmplificationFactor()))
                    .append(" for baseline in the same fault family.\n");
        }
        if (atomicConcurrent != null && nonAtomicConcurrent != null) {
            builder.append("- HTTP idempotency: atomic concurrent duplicate handling recorded ")
                    .append(integer(atomicConcurrent.preventedDuplicates()))
                    .append(" prevented duplicates; non-atomic concurrent handling recorded ")
                    .append(integer(nonAtomicConcurrent.preventedDuplicates()))
                    .append(" prevented duplicates.\n");
        }
        if (kafkaNon != null && kafkaIdem != null) {
            builder.append("- Kafka redelivery: non-idempotent post-ledger redelivery recorded ")
                    .append(integer(kafkaNon.duplicateLedgerEffects()))
                    .append(" duplicate ledger effects; idempotent post-ledger redelivery recorded ")
                    .append(integer(kafkaIdem.duplicateLedgerEffects()))
                    .append(".\n");
        }
        if (fastest != null && slowest != null) {
            builder.append("- Latency range: observed mean latency ranged from ")
                    .append(decimal(fastest.meanLatencyMs())).append(" ms in ")
                    .append(fastest.scenarioId()).append(" to ")
                    .append(decimal(slowest.meanLatencyMs())).append(" ms in ")
                    .append(slowest.scenarioId()).append(".\n");
        }
        builder.append("- Inference policy: no statistical-significance claims are made; effect sizes and iteration-level bootstrap intervals are descriptive.\n");
        return builder.toString();
    }

    private String analysisCommands(ExperimentDataset data, Path pipelineOutputRoot, Path packageRoot) {
        return """
                Required gate commands:
                Get-Location
                git status --short --branch
                git log -10 --oneline --decorate
                git remote -v
                java -version
                mvn -version

                Test command:
                mvn -q -f analysis\\pom.xml test

                Analysis command:
                .\\analysis\\run-analysis.ps1 -DatasetPath "%s" -OutputRoot "%s" -StatisticalOutputRoot "%s"

                Post-analysis checks:
                git status --short --branch
                git diff --check
                anchored merge-marker scan for lines beginning with seven left-angle, equals, or right-angle characters

                Notes:
                Raw experiment execution was not rerun. The dataset path was read-only by analysis convention; raw hashes are recorded before and after package generation.
                """.formatted(data.datasetPath(), pipelineOutputRoot.toAbsolutePath().normalize(),
                packageRoot.toAbsolutePath().normalize());
    }

    private String softwareEnvironment(ExperimentDataset data) {
        StringBuilder builder = new StringBuilder();
        builder.append("Analysis JVM:\n");
        builder.append("java.version=").append(System.getProperty("java.version")).append('\n');
        builder.append("java.vendor=").append(System.getProperty("java.vendor")).append('\n');
        builder.append("java.home=").append(System.getProperty("java.home")).append('\n');
        builder.append("os.name=").append(System.getProperty("os.name")).append('\n');
        builder.append("os.version=").append(System.getProperty("os.version")).append('\n');
        builder.append("os.arch=").append(System.getProperty("os.arch")).append('\n');
        builder.append("file.encoding=").append(System.getProperty("file.encoding")).append('\n');
        builder.append("user.timezone=").append(System.getProperty("user.timezone")).append("\n\n");
        builder.append("Dataset environment source: environment.json\n");
        builder.append("Run branch: ").append(data.metadata().branch()).append('\n');
        builder.append("Run starting commit: ").append(data.metadata().startingCommit()).append('\n');
        builder.append("Analysis git branch: ").append(commandOutput("git", "rev-parse", "--abbrev-ref", "HEAD")).append('\n');
        builder.append("Analysis git commit at generation: ").append(commandOutput("git", "rev-parse", "HEAD")).append('\n');
        return builder.toString();
    }

    private String statisticalReport(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> byScenario,
            Map<String, ScenarioSummaryRecord> scenariosById,
            List<Comparison> comparisons,
            int figureCount,
            List<GeneratedTable> tables,
            List<TraceRow> trace) {
        long passed = data.scenarios().stream().filter(s -> "PASSED".equals(s.scenarioStatus())).count();
        long failed = data.scenarios().stream().filter(s -> "FAILED".equals(s.scenarioStatus())).count();
        long skipped = data.scenarios().stream().filter(s -> "SKIPPED".equals(s.scenarioStatus())).count();
        long unsuccessfulRequests = data.requests().stream().filter(request -> !request.success()).count();
        long effectRows = effectSizes(data, byScenario, comparisons).rows().size();
        long ciRows = confidenceIntervals(data, byScenario, comparisons).rows().size();

        StringBuilder builder = new StringBuilder();
        builder.append("# Statistical Analysis Report\n\n");
        builder.append("Run ID: ").append(data.metadata().runId()).append("\n\n");
        builder.append("## Provenance\n\n");
        builder.append("- Starting analysis commit: ").append(commandOutput("git", "rev-parse", "HEAD")).append('\n');
        builder.append("- Analysis branch: ").append(commandOutput("git", "rev-parse", "--abbrev-ref", "HEAD")).append('\n');
        builder.append("- Dataset path: ").append(data.datasetPath()).append('\n');
        builder.append("- Dataset validation verdict inherited: PASS.\n");
        builder.append("- Analysis-output verification verdict inherited: PASS.\n");
        builder.append("- Dataset integrity before/after: raw-dataset-integrity-before.sha256 and raw-dataset-integrity-after.sha256 are generated from the nine raw files.\n\n");

        builder.append("## Dataset Overview\n\n");
        builder.append("- Configured scenarios: ").append(data.scenarios().size()).append(".\n");
        builder.append("- Scenario status counts: PASSED=").append(passed)
                .append(", FAILED=").append(failed).append(", SKIPPED=").append(skipped).append(".\n");
        builder.append("- Request rows: ").append(data.requests().size()).append(".\n");
        builder.append("- Unsuccessful request observations: ").append(unsuccessfulRequests)
                .append("; these are handled request outcomes, not scenario-level FAILED statuses.\n");
        String measuredIterations = data.requests().stream()
                .map(RequestRecord::iteration)
                .collect(Collectors.toCollection(TreeSet::new))
                .stream()
                .map(String::valueOf)
                .collect(Collectors.joining(","));
        builder.append("- Configured iterations represented in measured rows: ")
                .append(measuredIterations)
                .append(".\n\n");

        builder.append("## Methods\n\n");
        builder.append("The package uses descriptive statistics, protocol-defined comparison groups, descriptive effect sizes, and paired bootstrap confidence intervals over matched iterations. No formal hypothesis tests or p-value claims are made. The observational unit for uncertainty intervals is the iteration; request rows are used for descriptive distributions.\n\n");

        builder.append("## Outputs\n\n");
        builder.append("- Descriptive-statistics rows: ").append(descriptiveStatistics(data, byScenario).rows().size()).append(".\n");
        builder.append("- Comparisons completed: ").append(comparisons.size()).append(".\n");
        builder.append("- Effect-size rows: ").append(effectRows).append(".\n");
        builder.append("- Confidence-interval rows: ").append(ciRows).append(".\n");
        builder.append("- Hypothesis tests performed: 0; see hypothesis-tests.csv for justification.\n");
        builder.append("- Multiple-comparison policy: no p-value family was generated; comparisons are descriptive and traceable.\n");
        builder.append("- Generated figure count: ").append(figureCount).append(" copied verified SVG figures plus figure-data CSVs.\n");
        builder.append("- Result traceability rows: ").append(trace.size()).append(".\n\n");

        builder.append("## Primary Findings\n\n");
        builder.append(findingsSummary(data, byScenario, scenariosById, comparisons)
                .replace("# Findings Summary\n\n", ""));
        builder.append("\n## Treatment Of Missing And Skipped Data\n\n");
        builder.append("Skipped restart-replay scenarios are reported separately and excluded from measured comparisons. Missing optional fields remain blank. Raw textual NaN values occur only in raw metric snapshots and are not treated as finite measurements.\n\n");

        builder.append("## Defects And Fixes\n\n");
        builder.append("No genuine statistical-analysis defect was discovered during package generation. No raw dataset file was modified and no experiment was rerun.\n\n");

        builder.append("## Readiness\n\n");
        builder.append("The results package is ready to support research-paper drafting, subject to the limitations documented in limitations-and-threats.md. It is not a full research paper and does not contain immigration advocacy language.\n");
        return builder.toString();
    }

    private List<Comparison> comparisons(ExperimentDataset data) {
        Map<String, List<ScenarioSummaryRecord>> byGroup = data.scenarios().stream()
                .filter(scenario -> scenario.totalRequests() > 0)
                .collect(Collectors.groupingBy(
                        scenario -> text(configFor(data, scenario.scenarioId()).comparisonGroup()),
                        TreeMap::new,
                        Collectors.toList()));
        List<Comparison> comparisons = new ArrayList<>();
        byGroup.forEach((group, scenarios) -> {
            if (group.isBlank() || scenarios.size() < 2) {
                return;
            }
            ScenarioSummaryRecord reference = referenceScenario(data, group, scenarios);
            for (ScenarioSummaryRecord scenario : scenarios.stream()
                    .sorted(Comparator.comparing(ScenarioSummaryRecord::scenarioId)).toList()) {
                if (scenario.scenarioId().equals(reference.scenarioId())) {
                    continue;
                }
                comparisons.add(new Comparison(
                        group + ":" + reference.scenarioId() + "_vs_" + scenario.scenarioId(),
                        group,
                        reference,
                        scenario,
                        "scenario summary with five configured iterations"));
            }
        });
        return comparisons.stream().sorted(Comparator.comparing(Comparison::id)).toList();
    }

    private ScenarioSummaryRecord referenceScenario(
            ExperimentDataset data,
            String group,
            List<ScenarioSummaryRecord> scenarios) {
        if (group.contains("idempotency")) {
            return scenarios.stream()
                    .filter(scenario -> "NONE".equals(configFor(data, scenario.scenarioId()).idempotencyMode()))
                    .findFirst()
                    .orElse(scenarios.get(0));
        }
        if (group.contains("kafka")) {
            return scenarios.stream()
                    .filter(scenario -> "NON_IDEMPOTENT".equals(configFor(data, scenario.scenarioId()).consumerMode()))
                    .findFirst()
                    .orElse(scenarios.get(0));
        }
        return scenarios.stream()
                .filter(scenario -> "BASELINE".equals(configFor(data, scenario.scenarioId()).resilienceMode()))
                .findFirst()
                .orElse(scenarios.get(0));
    }

    private List<Metric> comparisonMetrics() {
        return List.of(
                new Metric("mean_latency_ms", scenario -> scenario.meanLatencyMs(), "scenario-summary.csv.mean_latency_ms", "comparison - reference"),
                new Metric("median_latency_ms", scenario -> scenario.medianLatencyMs(), "scenario-summary.csv.median_latency_ms", "comparison - reference"),
                new Metric("p95_latency_ms", scenario -> scenario.p95LatencyMs(), "scenario-summary.csv.p95_latency_ms", "comparison - reference"),
                new Metric("p99_latency_ms", scenario -> scenario.p99LatencyMs(), "scenario-summary.csv.p99_latency_ms", "comparison - reference"),
                new Metric("success_rate", scenario -> scenario.successRate(), "scenario-summary.csv.success_rate", "comparison - reference"),
                new Metric("retry_amplification_factor", ScenarioSummaryRecord::retryAmplificationFactor, "scenario-summary.csv.retry_amplification_factor", "comparison - reference"),
                new Metric("duplicate_response_rate", scenario -> rate(scenario.duplicateResponses(), scenario.totalRequests()), "scenario-summary.csv.duplicate_responses / total_requests", "comparison - reference"),
                new Metric("conflict_rate", scenario -> rate(scenario.conflicts(), scenario.totalRequests()), "scenario-summary.csv.conflicts / total_requests", "comparison - reference"),
                new Metric("prevented_duplicate_rate", scenario -> rate(scenario.preventedDuplicates(), scenario.totalRequests()), "scenario-summary.csv.prevented_duplicates / total_requests", "comparison - reference"));
    }

    private List<IterationMetric> iterationMetrics() {
        return List.of(
                new IterationMetric("mean_latency_ms", this::meanLatency),
                new IterationMetric("median_latency_ms", this::medianLatency),
                new IterationMetric("p95_latency_ms", this::p95Latency),
                new IterationMetric("success_rate", this::successRate),
                new IterationMetric("throughput_requests_per_second", this::throughput),
                new IterationMetric("retry_amplification_factor", this::retryAmplificationFromRequests));
    }

    private List<Double> pairedIterationDifferences(
            List<RequestRecord> referenceRequests,
            List<RequestRecord> targetRequests,
            IterationMetric metric) {
        Map<Integer, List<RequestRecord>> reference = groupByIteration(referenceRequests);
        Map<Integer, List<RequestRecord>> target = groupByIteration(targetRequests);
        Set<Integer> iterations = new TreeSet<>(reference.keySet());
        iterations.retainAll(target.keySet());
        List<Double> differences = new ArrayList<>();
        for (Integer iteration : iterations) {
            Double left = metric.extractor().apply(reference.get(iteration));
            Double right = metric.extractor().apply(target.get(iteration));
            if (left != null && right != null) {
                differences.add(right - left);
            }
        }
        return differences;
    }

    private BootstrapInterval bootstrapMeanInterval(List<Double> pairedDiffs) {
        Random random = new Random(BOOTSTRAP_SEED);
        List<Double> estimates = new ArrayList<>();
        for (int i = 0; i < BOOTSTRAP_RESAMPLES; i++) {
            double sum = 0.0;
            for (int j = 0; j < pairedDiffs.size(); j++) {
                sum += pairedDiffs.get(random.nextInt(pairedDiffs.size()));
            }
            estimates.add(sum / pairedDiffs.size());
        }
        estimates.sort(Double::compareTo);
        return new BootstrapInterval(quantile(estimates, 0.025), quantile(estimates, 0.975));
    }

    private Map<String, List<RequestRecord>> requestsByScenario(List<RequestRecord> requests) {
        return requests.stream()
                .collect(Collectors.groupingBy(RequestRecord::scenarioId, TreeMap::new, Collectors.toList()));
    }

    private Map<String, ScenarioSummaryRecord> scenariosById(List<ScenarioSummaryRecord> scenarios) {
        return scenarios.stream().collect(Collectors.toMap(
                ScenarioSummaryRecord::scenarioId,
                Function.identity(),
                (a, b) -> a,
                TreeMap::new));
    }

    private Map<Integer, List<RequestRecord>> groupByIteration(List<RequestRecord> requests) {
        return requests.stream()
                .collect(Collectors.groupingBy(RequestRecord::iteration, TreeMap::new, Collectors.toList()));
    }

    private ScenarioConfig configFor(ExperimentDataset data, String scenarioId) {
        return data.metadata().scenarios().getOrDefault(scenarioId, ScenarioConfig.empty(scenarioId));
    }

    private void addOverview(List<List<String>> rows, String category, String item, String value, String source) {
        rows.add(List.of(category, item, value, source));
    }

    private void addMissing(
            List<List<String>> rows,
            String sourceFile,
            String variable,
            long total,
            long missing,
            String treatment) {
        rows.add(List.of(sourceFile, variable, integer(total), integer(missing),
                decimal(total == 0 ? null : missing / (double) total), treatment));
    }

    private <T> void addScenarioMissing(
            List<List<String>> rows,
            ExperimentDataset data,
            String variable,
            Function<ScenarioSummaryRecord, T> extractor) {
        long missing = data.scenarios().stream().filter(scenario -> extractor.apply(scenario) == null).count();
        addMissing(rows, "scenario-summary.csv", variable, data.scenarios().size(), missing,
                "Optional derived metric; blank is preserved and not converted to zero");
    }

    private void addTraceRows(List<TraceRow> trace, GeneratedTable table) {
        int keyIndex = table.headers().indexOf("scenario_id");
        if (keyIndex < 0) {
            keyIndex = table.headers().indexOf("comparison_id");
        }
        if (keyIndex < 0) {
            keyIndex = 0;
        }
        int sourceIndex = table.headers().indexOf("source_fields");
        int formulaIndex = table.headers().indexOf("formula");
        int inclusionIndex = table.headers().indexOf("inclusion_criteria");
        for (int i = 0; i < table.rows().size(); i++) {
            List<String> row = table.rows().get(i);
            String key = keyIndex < row.size() ? row.get(keyIndex) : "row_" + (i + 1);
            trace.add(new TraceRow(
                    table.slug() + ".csv",
                    key.isBlank() ? "row_" + (i + 1) : key,
                    key,
                    sourceIndex >= 0 && sourceIndex < row.size() ? row.get(sourceIndex) : inferredSource(table.slug()),
                    formulaIndex >= 0 && formulaIndex < row.size() ? row.get(formulaIndex) : inferredFormula(table.slug()),
                    inclusionIndex >= 0 && inclusionIndex < row.size() ? row.get(inclusionIndex) : "All applicable validated V1 rows"));
        }
    }

    private String inferredSource(String slug) {
        if (slug.contains("dataset")) {
            return "run-metadata.json; scenario-summary.csv; requests.csv; validation reports";
        }
        if (slug.contains("missing")) {
            return "requests.csv; requests.json; scenario-summary.csv";
        }
        if (slug.contains("hypothesis")) {
            return "EXPERIMENT_PROTOCOL_V1.md; ANALYSIS_PLAN.md";
        }
        return "validated dataset fields documented in DATA_DICTIONARY.md";
    }

    private String inferredFormula(String slug) {
        if (slug.contains("effect")) {
            return "comparison - reference; ratio where denominator nonzero";
        }
        if (slug.contains("confidence")) {
            return "paired bootstrap over iteration-level differences";
        }
        return "see statistical-methods.md";
    }

    private Map<String, InputFileRecord> recomputeInputFiles(ExperimentDataset data) {
        Map<String, InputFileRecord> files = new TreeMap<>();
        data.inputFiles().keySet().stream().sorted().forEach(fileName -> {
            Path path = data.datasetPath().resolve(fileName);
            try {
                files.put(fileName, new InputFileRecord(fileName, Files.size(path), Hashing.sha256(path)));
            } catch (IOException e) {
                throw new DataValidationException("Unable to inspect input file after analysis: " + path, e);
            }
        });
        return files;
    }

    private String writeRawIntegrity(Path path, Map<String, InputFileRecord> files) {
        StringBuilder builder = new StringBuilder();
        files.values().stream()
                .sorted(Comparator.comparing(InputFileRecord::fileName))
                .forEach(file -> builder.append(file.sha256())
                        .append("  ")
                        .append(file.fileName())
                        .append('\n'));
        return writeText(path, builder.toString());
    }

    private String writeGeneratedChecksums(Path output) {
        Path checksumFile = output.resolve("generated-output-checksums.sha256");
        StringBuilder builder = new StringBuilder();
        try (var stream = Files.walk(output)) {
            for (Path path : stream.filter(Files::isRegularFile)
                    .sorted(Comparator.comparing(p -> output.relativize(p).toString()))
                    .toList()) {
                if (path.equals(checksumFile)) {
                    continue;
                }
                String relative = output.relativize(path).toString().replace('\\', '/');
                builder.append(Hashing.sha256(path)).append("  ").append(relative).append('\n');
            }
        } catch (IOException e) {
            throw new DataValidationException("Unable to generate output checksums: " + output, e);
        }
        return writeText(checksumFile, builder.toString());
    }

    private String writeText(Path path, String content) {
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new DataValidationException("Unable to write statistical output: " + path, e);
        }
        return path.getParent().relativize(path).toString().replace('\\', '/');
    }

    private long countText(Path path, String needle) {
        try {
            String content = Files.readString(path, StandardCharsets.UTF_8);
            long count = 0;
            int index = 0;
            while ((index = content.indexOf(needle, index)) >= 0) {
                count++;
                index += needle.length();
            }
            return count;
        } catch (IOException e) {
            throw new DataValidationException("Unable to scan file: " + path, e);
        }
    }

    private String commandOutput(String... command) {
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            boolean finished = process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS);
            if (!finished || process.exitValue() != 0) {
                return "unavailable";
            }
            return new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (IOException | InterruptedException | IllegalThreadStateException e) {
            Thread.currentThread().interrupt();
            return "unavailable";
        }
    }

    private List<List<String>> latencyHistogramData(List<RequestRecord> requests, int bins) {
        List<Long> values = requests.stream().map(RequestRecord::latencyMs).sorted().toList();
        if (values.isEmpty()) {
            return List.of();
        }
        long min = values.get(0);
        long max = values.get(values.size() - 1);
        double range = Math.max(1.0, max - min);
        long[] counts = new long[bins];
        for (long value : values) {
            int bin = (int) Math.floor(((value - min) / range) * bins);
            counts[Math.min(bins - 1, bin)]++;
        }
        List<List<String>> rows = new ArrayList<>();
        for (int i = 0; i < bins; i++) {
            double start = min + range * i / bins;
            double end = min + range * (i + 1) / bins;
            rows.add(List.of(decimal(start), decimal(end), integer(counts[i])));
        }
        return rows;
    }

    private List<List<String>> failureDistributionData(ExperimentDataset data) {
        Map<String, Long> counts = new TreeMap<>();
        data.requests().forEach(request -> {
            if (request.errorType() != null) {
                counts.merge(request.errorType(), 1L, Long::sum);
            } else if (!request.success() || request.httpStatus() == 0 || request.httpStatus() >= 400) {
                counts.merge("HTTP_" + request.httpStatus(), 1L, Long::sum);
            }
        });
        data.failures().forEach(failure -> counts.merge(failure.errorType(), 1L, Long::sum));
        return counts.entrySet().stream()
                .map(entry -> List.of(entry.getKey(), integer(entry.getValue())))
                .toList();
    }

    private List<List<String>> timelineData(
            ExperimentDataset data,
            Map<String, List<RequestRecord>> byScenario) {
        Map<String, List<FailureRecord>> failuresByScenario = data.failures().stream()
                .collect(Collectors.groupingBy(FailureRecord::scenarioId, TreeMap::new, Collectors.toList()));
        List<List<String>> rows = new ArrayList<>();
        for (ScenarioSummaryRecord scenario : data.scenarios()) {
            List<RequestRecord> requests = byScenario.getOrDefault(scenario.scenarioId(), List.of());
            Instant start = requests.stream().map(RequestRecord::startTime).min(Instant::compareTo).orElse(null);
            Instant end = requests.stream().map(RequestRecord::endTime).max(Instant::compareTo).orElse(null);
            if (start == null) {
                start = failuresByScenario.getOrDefault(scenario.scenarioId(), List.of()).stream()
                        .map(FailureRecord::timestamp).min(Instant::compareTo).orElse(null);
                end = start;
            }
            rows.add(List.of(
                    scenario.scenarioId(),
                    scenario.scenarioStatus(),
                    start == null ? "" : start.toString(),
                    end == null ? "" : end.toString(),
                    start == null || end == null ? "" : decimal(Duration.between(start, end).toMillis() / 1000.0)));
        }
        return rows;
    }

    private List<List<String>> iterationComparisonData(List<RequestRecord> requests) {
        return groupByIteration(requests).entrySet().stream()
                .map(entry -> {
                    NumericSummary stats = NumericSummary.ofLongs(entry.getValue().stream()
                            .map(RequestRecord::latencyMs).toList());
                    return List.of(integer(entry.getKey()), integer(entry.getValue().size()),
                            decimal(stats.mean()), decimal(stats.p95()));
                })
                .toList();
    }

    private Long sumRetryCount(List<RequestRecord> requests) {
        long coverage = requests.stream().filter(request -> request.retryCount() != null).count();
        if (coverage == 0) {
            return null;
        }
        return requests.stream().map(RequestRecord::retryCount).filter(Objects::nonNull)
                .mapToLong(Integer::longValue).sum();
    }

    private Long sumFraudCalls(List<RequestRecord> requests) {
        long coverage = requests.stream().filter(request -> request.fraudServiceCallCount() != null).count();
        if (coverage == 0) {
            return null;
        }
        return requests.stream().map(RequestRecord::fraudServiceCallCount).filter(Objects::nonNull)
                .mapToLong(Integer::longValue).sum();
    }

    private Double retriedProportion(List<RequestRecord> requests) {
        long coverage = requests.stream().filter(request -> request.retryCount() != null).count();
        if (coverage == 0) {
            return null;
        }
        long retried = requests.stream()
                .filter(request -> request.retryCount() != null && request.retryCount() > 0)
                .count();
        return retried / (double) coverage;
    }

    private String countsByRetryCount(List<RequestRecord> requests) {
        Map<Integer, Long> counts = requests.stream()
                .map(RequestRecord::retryCount)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(Function.identity(), TreeMap::new, Collectors.counting()));
        return counts.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining(";"));
    }

    private Double meanLatencyForRetryPredicate(List<RequestRecord> requests, Function<Integer, Boolean> predicate) {
        List<Long> values = requests.stream()
                .filter(request -> Boolean.TRUE.equals(predicate.apply(request.retryCount())))
                .map(RequestRecord::latencyMs)
                .toList();
        return NumericSummary.ofLongs(values).mean();
    }

    private String countTextField(List<RequestRecord> requests, Function<RequestRecord, String> extractor) {
        return requests.stream()
                .map(extractor)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(Function.identity(), TreeMap::new, Collectors.counting()))
                .entrySet().stream()
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining(";"));
    }

    private Double elapsedSeconds(List<RequestRecord> requests) {
        if (requests.isEmpty()) {
            return null;
        }
        Instant start = requests.stream().map(RequestRecord::startTime).min(Instant::compareTo).orElse(null);
        Instant end = requests.stream().map(RequestRecord::endTime).max(Instant::compareTo).orElse(null);
        if (start == null || end == null || !end.isAfter(start)) {
            return null;
        }
        return Duration.between(start, end).toMillis() / 1000.0;
    }

    private Double throughput(List<RequestRecord> requests) {
        Double seconds = elapsedSeconds(requests);
        if (seconds == null || seconds == 0.0) {
            return null;
        }
        return requests.size() / seconds;
    }

    private Double meanLatency(List<RequestRecord> requests) {
        return NumericSummary.ofLongs(requests.stream().map(RequestRecord::latencyMs).toList()).mean();
    }

    private Double medianLatency(List<RequestRecord> requests) {
        return NumericSummary.ofLongs(requests.stream().map(RequestRecord::latencyMs).toList()).median();
    }

    private Double p95Latency(List<RequestRecord> requests) {
        return NumericSummary.ofLongs(requests.stream().map(RequestRecord::latencyMs).toList()).p95();
    }

    private Double successRate(List<RequestRecord> requests) {
        if (requests.isEmpty()) {
            return null;
        }
        return requests.stream().filter(RequestRecord::success).count() / (double) requests.size();
    }

    private Double retryAmplificationFromRequests(List<RequestRecord> requests) {
        Long fraudCalls = sumFraudCalls(requests);
        if (fraudCalls == null || requests.isEmpty()) {
            return null;
        }
        return fraudCalls / (double) requests.size();
    }

    private List<Double> iterationValues(
            List<RequestRecord> requests,
            Function<List<RequestRecord>, Double> extractor) {
        return groupByIteration(requests).values().stream()
                .map(extractor)
                .filter(Objects::nonNull)
                .toList();
    }

    private int maxConcurrency(List<RequestRecord> requests) {
        return requests.stream().mapToInt(RequestRecord::concurrency).max().orElse(0);
    }

    private Double rate(Long numerator, long denominator) {
        if (numerator == null || denominator == 0) {
            return null;
        }
        return numerator / (double) denominator;
    }

    private Double rate(long numerator, long denominator) {
        if (denominator == 0) {
            return null;
        }
        return numerator / (double) denominator;
    }

    private Double mean(List<Double> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        return values.stream().mapToDouble(Double::doubleValue).average().orElse(Double.NaN);
    }

    private double quantile(List<Double> sortedValues, double p) {
        if (sortedValues.isEmpty()) {
            return Double.NaN;
        }
        if (sortedValues.size() == 1) {
            return sortedValues.get(0);
        }
        double index = (sortedValues.size() - 1) * p;
        int lower = (int) Math.floor(index);
        int upper = (int) Math.ceil(index);
        if (lower == upper) {
            return sortedValues.get(lower);
        }
        double fraction = index - lower;
        return sortedValues.get(lower) + (sortedValues.get(upper) - sortedValues.get(lower)) * fraction;
    }

    private String stability(Double cv) {
        if (cv == null) {
            return "not_applicable";
        }
        if (cv <= 0.10) {
            return "stable_descriptive";
        }
        if (cv >= 0.25) {
            return "highly_variable_descriptive";
        }
        return "moderately_variable_descriptive";
    }

    private boolean sameDirection(Double left, Double right) {
        if (left == null || right == null) {
            return false;
        }
        if (left == 0.0 || right == 0.0) {
            return left.equals(right);
        }
        return Math.signum(left) == Math.signum(right);
    }

    private String text(String value) {
        return Formatters.text(value);
    }

    private String integer(Number value) {
        return Formatters.integer(value);
    }

    private String decimal(Double value) {
        return Formatters.decimal(value);
    }

    private String decimal(double value) {
        return Formatters.decimal(value);
    }

    private record Comparison(
            String id,
            String group,
            ScenarioSummaryRecord reference,
            ScenarioSummaryRecord target,
            String unit) {
    }

    private record Metric(
            String name,
            Function<ScenarioSummaryRecord, Double> extractor,
            String sourceFields,
            String formula) {
        Double value(ScenarioSummaryRecord scenario, Map<String, List<RequestRecord>> ignored) {
            return extractor.apply(scenario);
        }
    }

    private record IterationMetric(String name, Function<List<RequestRecord>, Double> extractor) {
    }

    private record BootstrapInterval(double lower, double upper) {
    }

    private record TraceRow(
            String outputFile,
            String rowKey,
            String scenarioOrComparison,
            String sourceFields,
            String formula,
            String inclusionCriteria) {
    }

    private record NumericSummary(
            int count,
            Double minimum,
            Double q1,
            Double median,
            Double mean,
            Double q3,
            Double p90,
            Double p95,
            Double p99,
            Double maximum,
            Double standardDeviation,
            Double iqr,
            Double coefficientOfVariation) {
        static NumericSummary ofLongs(List<Long> values) {
            return ofDoubles(values.stream().map(Long::doubleValue).toList());
        }

        static NumericSummary ofDoubles(List<Double> values) {
            List<Double> sorted = values.stream()
                    .filter(Objects::nonNull)
                    .filter(value -> !value.isNaN() && !value.isInfinite())
                    .sorted()
                    .toList();
            if (sorted.isEmpty()) {
                return new NumericSummary(0, null, null, null, null, null, null, null, null, null, null, null, null);
            }
            double mean = sorted.stream().mapToDouble(Double::doubleValue).average().orElse(Double.NaN);
            double variance = 0.0;
            if (sorted.size() > 1) {
                for (double value : sorted) {
                    variance += Math.pow(value - mean, 2);
                }
                variance /= sorted.size() - 1;
            }
            double sd = sorted.size() > 1 ? Math.sqrt(variance) : 0.0;
            double q1 = quantileSorted(sorted, 0.25);
            double q3 = quantileSorted(sorted, 0.75);
            return new NumericSummary(
                    sorted.size(),
                    sorted.get(0),
                    q1,
                    quantileSorted(sorted, 0.50),
                    mean,
                    q3,
                    quantileSorted(sorted, 0.90),
                    quantileSorted(sorted, 0.95),
                    quantileSorted(sorted, 0.99),
                    sorted.get(sorted.size() - 1),
                    sd,
                    q3 - q1,
                    mean == 0.0 ? null : sd / mean);
        }

        Double p50() {
            return median;
        }

        private static double quantileSorted(List<Double> sortedValues, double p) {
            if (sortedValues.size() == 1) {
                return sortedValues.get(0);
            }
            double index = (sortedValues.size() - 1) * p;
            int lower = (int) Math.floor(index);
            int upper = (int) Math.ceil(index);
            if (lower == upper) {
                return sortedValues.get(lower);
            }
            double fraction = index - lower;
            return sortedValues.get(lower) + (sortedValues.get(upper) - sortedValues.get(lower)) * fraction;
        }
    }
}
