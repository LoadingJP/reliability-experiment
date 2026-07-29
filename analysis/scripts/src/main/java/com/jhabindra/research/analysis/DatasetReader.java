package com.jhabindra.research.analysis;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

final class DatasetReader {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AnalysisConfig config;

    DatasetReader(AnalysisConfig config) {
        this.config = config;
    }

    ExperimentDataset read(Path datasetPath) {
        Path root = datasetPath.toAbsolutePath().normalize();
        if (!Files.isDirectory(root)) {
            throw new DataValidationException("Dataset path is not a directory: " + root);
        }

        Map<String, Path> files = resolveRequiredFiles(root);
        Map<String, InputFileRecord> manifest = inputManifest(files);
        List<String> warnings = new ArrayList<>();

        CsvTable requestsCsv = CsvTable.read(files.get("requests.csv"));
        requestsCsv.requireColumns(config.requiredCsvColumns("requests.csv"), "requests.csv");
        List<RequestRecord> csvRequests = requestsCsv.rows().stream()
                .map(RequestRecord::fromCsv)
                .sorted(Comparator.comparing(RequestRecord::scenarioId)
                        .thenComparingInt(RequestRecord::iteration)
                        .thenComparingInt(RequestRecord::requestIndex)
                        .thenComparing(RequestRecord::requestId))
                .toList();

        JsonNode requestsJson = readJson(files.get("requests.json"), "requests.json");
        requireArray("requests.json", requestsJson);
        validateJsonRequiredFields("requests.json", requestsJson);
        Map<String, RequestJsonExtras> extrasByRequestId = parseRequestExtras(requestsJson, warnings);
        List<RequestRecord> requests = enrichRequests(csvRequests, extrasByRequestId);

        CsvTable scenarioCsv = CsvTable.read(files.get("scenario-summary.csv"));
        scenarioCsv.requireColumns(config.requiredCsvColumns("scenario-summary.csv"), "scenario-summary.csv");
        List<ScenarioSummaryRecord> scenarios = scenarioCsv.rows().stream()
                .map(ScenarioSummaryRecord::fromCsv)
                .sorted(Comparator.comparing(ScenarioSummaryRecord::scenarioId))
                .toList();

        JsonNode scenarioJson = readJson(files.get("scenario-summary.json"), "scenario-summary.json");
        requireArray("scenario-summary.json", scenarioJson);
        validateJsonRequiredFields("scenario-summary.json", scenarioJson);
        validateScenarioJsonMatchesCsv(scenarioJson, scenarios);

        JsonNode failuresJson = readJson(files.get("failures.json"), "failures.json");
        requireArray("failures.json", failuresJson);
        validateJsonRequiredFields("failures.json", failuresJson);
        List<FailureRecord> failures = parseFailures(failuresJson);

        JsonNode metricsBeforeJson = readJson(files.get("metrics-before.json"), "metrics-before.json");
        requireArray("metrics-before.json", metricsBeforeJson);
        validateJsonRequiredFields("metrics-before.json", metricsBeforeJson);
        int metricsBeforeCount = metricsBeforeJson.size();

        JsonNode metricsAfterJson = readJson(files.get("metrics-after.json"), "metrics-after.json");
        requireArray("metrics-after.json", metricsAfterJson);
        validateJsonRequiredFields("metrics-after.json", metricsAfterJson);
        int metricsAfterCount = metricsAfterJson.size();

        JsonNode environmentJson = readJson(files.get("environment.json"), "environment.json");
        requireObject("environment.json", environmentJson);
        validateJsonRequiredFields("environment.json", environmentJson);

        JsonNode runMetadataJson = readJson(files.get("run-metadata.json"), "run-metadata.json");
        requireObject("run-metadata.json", runMetadataJson);
        validateJsonRequiredFields("run-metadata.json", runMetadataJson);
        RunMetadata metadata = parseRunMetadata(runMetadataJson, warnings);

        validateRunConsistency(metadata.runId(), requests, scenarios, failures, metricsBeforeJson, metricsAfterJson);
        validateScenarioCoverage(requests, scenarios, failures);

        warnings.sort(String::compareTo);
        return new ExperimentDataset(
                root,
                metadata,
                requests,
                scenarios,
                failures,
                metricsBeforeCount,
                metricsAfterCount,
                List.copyOf(warnings),
                manifest);
    }

    private Map<String, Path> resolveRequiredFiles(Path root) {
        Map<String, Path> files = new LinkedHashMap<>();
        List<String> missing = new ArrayList<>();
        for (String fileName : config.requiredFiles()) {
            Path path = root.resolve(fileName);
            if (!Files.isRegularFile(path)) {
                missing.add(fileName);
            } else {
                files.put(fileName, path);
            }
        }
        if (!missing.isEmpty()) {
            throw new DataValidationException("Missing required dataset files: " + missing);
        }
        return files;
    }

    private Map<String, InputFileRecord> inputManifest(Map<String, Path> files) {
        Map<String, InputFileRecord> manifest = new TreeMap<>();
        files.forEach((fileName, path) -> {
            try {
                manifest.put(fileName, new InputFileRecord(fileName, Files.size(path), Hashing.sha256(path)));
            } catch (IOException e) {
                throw new DataValidationException("Unable to inspect input file: " + path, e);
            }
        });
        return manifest;
    }

    private JsonNode readJson(Path path, String fileName) {
        try {
            return MAPPER.readTree(path.toFile());
        } catch (JsonProcessingException e) {
            throw new DataValidationException("Malformed JSON in " + fileName + ": " + e.getOriginalMessage(), e);
        } catch (IOException e) {
            throw new DataValidationException("Unable to read JSON file: " + fileName, e);
        }
    }

    private void requireArray(String fileName, JsonNode node) {
        if (!node.isArray()) {
            throw new DataValidationException(fileName + " must contain a JSON array");
        }
    }

    private void requireObject(String fileName, JsonNode node) {
        if (!node.isObject()) {
            throw new DataValidationException(fileName + " must contain a JSON object");
        }
    }

    private void validateJsonRequiredFields(String fileName, JsonNode root) {
        List<String> fields = config.requiredJsonFields(fileName);
        if (fields.isEmpty()) {
            return;
        }
        if (root.isArray()) {
            for (int i = 0; i < root.size(); i++) {
                JsonNode item = root.get(i);
                if (!item.isObject()) {
                    throw new DataValidationException(fileName + "[" + i + "] must be a JSON object");
                }
                requireFields(fileName + "[" + i + "]", item, fields);
            }
        } else {
            requireFields(fileName, root, fields);
        }
    }

    private void requireFields(String source, JsonNode node, List<String> fields) {
        for (String field : fields) {
            if (!node.has(field)) {
                throw new DataValidationException("Missing required JSON field " + source + "." + field);
            }
        }
    }

    private Map<String, RequestJsonExtras> parseRequestExtras(JsonNode root, List<String> warnings) {
        Map<String, RequestJsonExtras> records = new LinkedHashMap<>();
        Map<String, Integer> missingOptionalCounts = new TreeMap<>();
        for (int i = 0; i < root.size(); i++) {
            JsonNode node = root.get(i);
            String source = "requests.json[" + i + "]";
            for (String optional : config.optionalRequestJsonFields()) {
                if (!node.has(optional)) {
                    missingOptionalCounts.merge(optional, 1, Integer::sum);
                }
            }
            RequestJsonExtras extras = RequestJsonExtras.fromJson(node, source);
            if (records.put(extras.requestId(), extras) != null) {
                throw new DataValidationException("Duplicate requestId in requests.json: " + extras.requestId());
            }
        }
        missingOptionalCounts.forEach((field, count) -> warnings.add(
                "requests.json missing optional field " + field + " in " + count + " of " + root.size() + " records"));
        return records;
    }

    private List<RequestRecord> enrichRequests(
            List<RequestRecord> csvRequests,
            Map<String, RequestJsonExtras> extrasByRequestId) {
        if (csvRequests.size() != extrasByRequestId.size()) {
            throw new DataValidationException(
                    "requests.csv row count (" + csvRequests.size() + ") does not match requests.json row count ("
                            + extrasByRequestId.size() + ")");
        }
        Set<String> seen = new LinkedHashSet<>();
        List<RequestRecord> enriched = new ArrayList<>();
        for (RequestRecord request : csvRequests) {
            if (!seen.add(request.requestId())) {
                throw new DataValidationException("Duplicate request_id in requests.csv: " + request.requestId());
            }
            RequestJsonExtras extras = extrasByRequestId.get(request.requestId());
            if (extras == null) {
                throw new DataValidationException("requests.json is missing requestId from CSV: " + request.requestId());
            }
            enriched.add(request.withJsonExtras(extras));
        }
        return List.copyOf(enriched);
    }

    private void validateScenarioJsonMatchesCsv(JsonNode scenarioJson, List<ScenarioSummaryRecord> scenarios) {
        Set<String> csvIds = new TreeSet<>();
        scenarios.forEach(scenario -> {
            if (!csvIds.add(scenario.scenarioId())) {
                throw new DataValidationException("Duplicate scenario_id in scenario-summary.csv: " + scenario.scenarioId());
            }
        });

        Set<String> jsonIds = new TreeSet<>();
        for (int i = 0; i < scenarioJson.size(); i++) {
            JsonNode node = scenarioJson.get(i);
            String source = "scenario-summary.json[" + i + "]";
            String scenarioId = DataParsers.requiredText(node, "scenarioId", source);
            if (!jsonIds.add(scenarioId)) {
                throw new DataValidationException("Duplicate scenarioId in scenario-summary.json: " + scenarioId);
            }
            DataParsers.requiredText(node, "runId", source);
            DataParsers.requiredLong(node, "totalRequests", source);
            DataParsers.requiredLong(node, "successfulRequests", source);
            DataParsers.requiredLong(node, "failedRequests", source);
            DataParsers.requiredDouble(node, "successRate", source);
        }
        if (!csvIds.equals(jsonIds)) {
            throw new DataValidationException(
                    "Scenario IDs differ between scenario-summary.csv and scenario-summary.json");
        }
    }

    private List<FailureRecord> parseFailures(JsonNode root) {
        List<FailureRecord> records = new ArrayList<>();
        for (int i = 0; i < root.size(); i++) {
            records.add(FailureRecord.fromJson(root.get(i), "failures.json[" + i + "]"));
        }
        records.sort(Comparator.comparing(FailureRecord::scenarioId)
                .thenComparing(FailureRecord::phase)
                .thenComparing(FailureRecord::errorType)
                .thenComparing(FailureRecord::timestamp));
        return List.copyOf(records);
    }

    private RunMetadata parseRunMetadata(JsonNode root, List<String> warnings) {
        String runId = DataParsers.requiredText(root, "runId", "run-metadata.json");
        Instant startedAt = DataParsers.requiredInstant(root, "startedAt", "run-metadata.json");
        Instant completedAt = DataParsers.requiredInstant(root, "completedAt", "run-metadata.json");
        String startingCommit = DataParsers.requiredText(root, "startingCommit", "run-metadata.json");
        String branch = DataParsers.requiredText(root, "branch", "run-metadata.json");

        Map<String, ScenarioConfig> scenarios = new TreeMap<>();
        JsonNode scenarioArray = root.path("configuration").path("scenarios");
        if (!scenarioArray.isArray()) {
            warnings.add("run-metadata.json missing optional configuration.scenarios array");
        } else {
            Map<String, Integer> missingOptionalCounts = new TreeMap<>();
            for (int i = 0; i < scenarioArray.size(); i++) {
                JsonNode scenario = scenarioArray.get(i);
                String source = "run-metadata.json.configuration.scenarios[" + i + "]";
                String scenarioId = DataParsers.requiredText(scenario, "scenarioId", source);
                for (String optional : config.optionalScenarioConfigFields()) {
                    if (!scenario.has(optional)) {
                        missingOptionalCounts.merge(optional, 1, Integer::sum);
                    }
                }
                ScenarioConfig parsed = new ScenarioConfig(
                        scenarioId,
                        DataParsers.nullableText(scenario, "family"),
                        DataParsers.nullableText(scenario, "comparisonGroup"),
                        DataParsers.nullableText(scenario, "fraudMode"),
                        DataParsers.nullableText(scenario, "resilienceMode"),
                        DataParsers.nullableText(scenario, "idempotencyMode"),
                        DataParsers.nullableText(scenario, "consumerMode"),
                        DataParsers.nullableText(scenario, "consumerFaultMode"),
                        DataParsers.nullableText(scenario, "idempotencyKeyStrategy"),
                        nullableBoolean(scenario, "changedPayloadDuplicate", source),
                        nullableBoolean(scenario, "dockerOnly", source),
                        nullableBoolean(scenario, "requiresEventConsumer", source),
                        nullableBoolean(scenario, "requiresExternalRestart", source));
                if (scenarios.put(scenarioId, parsed) != null) {
                    throw new DataValidationException("Duplicate scenarioId in run metadata: " + scenarioId);
                }
            }
            missingOptionalCounts.forEach((field, count) -> warnings.add(
                    "run-metadata.json configuration.scenarios missing optional field "
                            + field + " in " + count + " of " + scenarioArray.size() + " records"));
        }
        return new RunMetadata(runId, startedAt, completedAt, startingCommit, branch, Map.copyOf(scenarios));
    }

    private Boolean nullableBoolean(JsonNode node, String field, String source) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isBoolean()) {
            throw new DataValidationException("Invalid boolean for " + source + "." + field + ": " + value);
        }
        return value.asBoolean();
    }

    private void validateRunConsistency(
            String runId,
            List<RequestRecord> requests,
            List<ScenarioSummaryRecord> scenarios,
            List<FailureRecord> failures,
            JsonNode metricsBefore,
            JsonNode metricsAfter) {
        requests.stream()
                .filter(request -> !runId.equals(request.runId()))
                .findFirst()
                .ifPresent(request -> {
                    throw new DataValidationException("requests.csv run_id does not match run metadata: "
                            + request.runId());
                });
        scenarios.stream()
                .filter(scenario -> !runId.equals(scenario.runId()))
                .findFirst()
                .ifPresent(scenario -> {
                    throw new DataValidationException("scenario-summary.csv run_id does not match run metadata: "
                            + scenario.runId());
                });
        failures.stream()
                .filter(failure -> !runId.equals(failure.runId()))
                .findFirst()
                .ifPresent(failure -> {
                    throw new DataValidationException("failures.json runId does not match run metadata: "
                            + failure.runId());
                });
        validateMetricRunIds("metrics-before.json", metricsBefore, runId);
        validateMetricRunIds("metrics-after.json", metricsAfter, runId);
    }

    private void validateMetricRunIds(String fileName, JsonNode root, String runId) {
        for (int i = 0; i < root.size(); i++) {
            String metricRunId = DataParsers.requiredText(root.get(i), "runId", fileName + "[" + i + "]");
            if (!runId.equals(metricRunId)) {
                throw new DataValidationException(fileName + "[" + i + "].runId does not match run metadata");
            }
        }
    }

    private void validateScenarioCoverage(
            List<RequestRecord> requests,
            List<ScenarioSummaryRecord> scenarios,
            List<FailureRecord> failures) {
        Set<String> scenarioIds = new TreeSet<>();
        scenarios.forEach(scenario -> scenarioIds.add(scenario.scenarioId()));

        requests.stream()
                .map(RequestRecord::scenarioId)
                .filter(id -> !scenarioIds.contains(id))
                .findFirst()
                .ifPresent(id -> {
                    throw new DataValidationException("requests.csv contains scenario not present in scenario summary: " + id);
                });

        failures.stream()
                .map(FailureRecord::scenarioId)
                .filter(id -> !scenarioIds.contains(id))
                .findFirst()
                .ifPresent(id -> {
                    throw new DataValidationException("failures.json contains scenario not present in scenario summary: " + id);
                });
    }
}
