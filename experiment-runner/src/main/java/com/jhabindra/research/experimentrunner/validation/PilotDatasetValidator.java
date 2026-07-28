package com.jhabindra.research.experimentrunner.validation;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.jhabindra.research.experimentrunner.config.ExperimentConfig;
import com.jhabindra.research.experimentrunner.config.ExperimentConfigLoader;
import com.jhabindra.research.experimentrunner.config.IdempotencyKeyStrategy;
import com.jhabindra.research.experimentrunner.config.ScenarioDefinition;
import com.jhabindra.research.experimentrunner.core.ExperimentIds;
import com.jhabindra.research.experimentrunner.core.MetricSnapshots;
import com.jhabindra.research.experimentrunner.core.ScenarioSummarizer;
import com.jhabindra.research.experimentrunner.model.MetricSnapshot;
import com.jhabindra.research.experimentrunner.model.RequestObservation;
import com.jhabindra.research.experimentrunner.model.ScenarioStatus;
import com.jhabindra.research.experimentrunner.model.ScenarioSummary;

import java.io.BufferedInputStream;
import java.io.BufferedWriter;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

public class PilotDatasetValidator {

    private static final ObjectMapper JSON = new ObjectMapper(JsonFactory.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .build())
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private static final ObjectMapper OUTPUT_JSON = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .enable(SerializationFeature.INDENT_OUTPUT);

    private static final List<String> REQUIRED_FILES = List.of(
            "run-metadata.json",
            "environment.json",
            "requests.csv",
            "requests.json",
            "metrics-before.json",
            "metrics-after.json",
            "scenario-summary.csv",
            "scenario-summary.json",
            "failures.json");

    private static final List<String> REQUEST_HEADERS = List.of(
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

    private static final List<String> SUMMARY_HEADERS = List.of(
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

    private static final Set<String> REQUIRED_SUMMARY_METRICS = Set.of(
            "fraud.requests.received",
            "event.consumer.ledger.effects.created.total",
            "event.consumer.ledger.effects.duplicate.total",
            "event.consumer.ledger.effects.prevented.total",
            "payment.idempotency.prevented.duplicate.executions.total");
    private static final Set<String> NULLABLE_SUMMARY_NUMERIC_FIELDS = Set.of(
            "observed_fraud_calls",
            "ledger_entries",
            "duplicate_ledger_effects",
            "prevented_duplicates");

    private static final Set<String> FRAUD_MODES = Set.of(
            "NORMAL", "SLOW", "VARIABLE_LATENCY", "INTERMITTENT_FAILURE", "HTTP_ERROR", "TIMEOUT");
    private static final Set<String> RESILIENCE_MODES = Set.of("BASELINE", "NAIVE_RETRY", "CONTROLLED", "COORDINATED");
    private static final Set<String> IDEMPOTENCY_MODES = Set.of("NONE", "NON_ATOMIC", "ATOMIC");
    private static final Set<String> CONSUMER_MODES = Set.of("NON_IDEMPOTENT", "IDEMPOTENT");
    private static final Set<String> CONSUMER_FAULT_MODES = Set.of(
            "NORMAL",
            "PROCESSING_DELAY",
            "INTERMITTENT_FAILURE",
            "FAIL_BEFORE_PROCESSING",
            "FAIL_AFTER_LEDGER_WRITE_BEFORE_OFFSET_COMMIT");
    private static final Set<String> SUMMARY_STATUSES = Set.of("PASSED", "FAILED", "SKIPPED");
    private static final Set<String> PLACEHOLDERS = Set.of("TODO", "TBD", "SAMPLE", "X", "Y", "SYNTHETIC");

    public ValidationSummary validate(Path datasetPath, Path configPath, Path outputPath) throws IOException {
        Path dataset = datasetPath.toAbsolutePath().normalize();
        Path config = configPath.toAbsolutePath().normalize();
        Path output = outputPath.toAbsolutePath().normalize();
        Files.createDirectories(output);

        ExperimentConfig experimentConfig = ExperimentConfigLoader.load(config);
        Map<String, ScenarioDefinition> scenarios = experimentConfig.getScenarios().stream()
                .collect(Collectors.toMap(ScenarioDefinition::getScenarioId, Function.identity(), (a, b) -> a, LinkedHashMap::new));
        ValidationState state = new ValidationState(dataset, config, output, scenarios);

        state.fileInventories.addAll(inventoryFiles(dataset));
        verifyRequiredFiles(state);
        verifyChecksums(state);
        writeChecksumArtifacts(state);

        if (state.rawChecksumFailure) {
            ValidationSummary summary = buildSummary(state, null, 0, 0, 0, "FAILED", "FAILED", "FAILED", "FAILED", "FAILED", "FAILED", "FAILED", "FAILED");
            writeAllArtifacts(state, summary);
            return summary;
        }

        Map<String, JsonNode> jsonFiles = parseJsonFiles(state);
        ParsedCsv requestsCsv = parseCsvFile(state, dataset.resolve("requests.csv"), REQUEST_HEADERS, "requests.csv");
        ParsedCsv summaryCsv = parseCsvFile(state, dataset.resolve("scenario-summary.csv"), SUMMARY_HEADERS, "scenario-summary.csv");

        validateCsvRows(state, requestsCsv, summaryCsv);
        validateJsonRequiredFields(state, jsonFiles);
        collectJsonInventories(state, jsonFiles);

        List<RequestObservation> requests = convertList(jsonFiles.get("requests.json"), new TypeReference<>() { });
        List<ScenarioSummary> jsonSummaries = convertList(jsonFiles.get("scenario-summary.json"), new TypeReference<>() { });
        List<MetricSnapshot> beforeSnapshots = convertList(jsonFiles.get("metrics-before.json"), new TypeReference<>() { });
        List<MetricSnapshot> afterSnapshots = convertList(jsonFiles.get("metrics-after.json"), new TypeReference<>() { });

        compareRequestsCsvAndJson(state, requestsCsv, requests);
        compareSummaryCsvAndJson(state, summaryCsv, jsonSummaries);
        validateIdentifiers(state, requests, jsonSummaries, jsonFiles);
        String temporalResult = validateTemporalIntegrity(state, requests, beforeSnapshots, afterSnapshots, jsonFiles.get("run-metadata.json"));
        String protocolResult = validateProtocolCoverage(state, requests, jsonSummaries, jsonFiles.get("run-metadata.json"));
        String summaryResult = recalculateSummaries(state, requests, jsonSummaries, beforeSnapshots, afterSnapshots);
        validateMetricsMissingBetweenSnapshots(state, beforeSnapshots, afterSnapshots);

        String runId = runId(jsonFiles.get("run-metadata.json"), requests, jsonSummaries);
        int requestCount = requests.size();
        int scenarioCount = jsonSummaries.size();
        int iterationCount = observedIterationCount(requests);

        String jsonResult = state.schemaFindings.stream().noneMatch(Finding::isCritical) ? "PASSED" : "FAILED";
        String csvResult = state.schemaFindings.stream()
                .filter(f -> f.artifact().endsWith(".csv"))
                .noneMatch(Finding::isCritical) ? "PASSED" : "FAILED";
        String identifierResult = state.identifierFindings.stream().noneMatch(Finding::isCritical) ? "PASSED" : "FAILED";
        String consistencyResult = state.consistencyFindings.stream().noneMatch(Finding::isCritical) ? "PASSED" : "FAILED";
        String missingResult = state.missingDataFindings.stream().noneMatch(Finding::isCritical) ? "PASSED" : "FAILED";

        ValidationSummary summary = buildSummary(
                state,
                runId,
                requestCount,
                scenarioCount,
                iterationCount,
                jsonResult,
                csvResult,
                identifierResult,
                temporalResult,
                consistencyResult,
                summaryResult,
                protocolResult,
                missingResult);
        writeAllArtifacts(state, summary);
        return summary;
    }

    private List<FileInventoryRow> inventoryFiles(Path dataset) throws IOException {
        if (!Files.isDirectory(dataset)) {
            return List.of();
        }
        try (var stream = Files.walk(dataset)) {
            return stream
                    .filter(Files::isRegularFile)
                    .sorted()
                    .map(path -> {
                        try {
                            String rel = relative(dataset, path);
                            return new FileInventoryRow(
                                    rel,
                                    REQUIRED_FILES.contains(rel) ? "REQUIRED" : "EXTRA",
                                    Files.size(path),
                                    Files.size(path) > 0 ? "PRESENT_NONEMPTY" : "PRESENT_EMPTY_UNEXPECTED",
                                    "",
                                    "");
                        } catch (IOException ex) {
                            throw new IllegalStateException(ex);
                        }
                    })
                    .toList();
        } catch (IllegalStateException ex) {
            if (ex.getCause() instanceof IOException io) {
                throw io;
            }
            throw ex;
        }
    }

    private void verifyRequiredFiles(ValidationState state) throws IOException {
        Set<String> present = state.fileInventories.stream()
                .map(FileInventoryRow::file)
                .collect(Collectors.toSet());
        for (String file : REQUIRED_FILES) {
            Path path = state.dataset.resolve(file);
            if (!present.contains(file)) {
                state.fileInventories.add(new FileInventoryRow(file, "REQUIRED", 0, "MISSING", "", "Required output file is absent"));
                state.schemaFindings.add(Finding.critical(file, "file", "presence", "Required output file is missing", "present", "missing"));
                continue;
            }
            if (Files.size(path) == 0) {
                state.schemaFindings.add(Finding.critical(file, "file", "size", "Required output file is empty", "nonempty", "empty"));
            }
        }
    }

    private void verifyChecksums(ValidationState state) throws IOException {
        Path manifest = Path.of(state.dataset.toString() + ".sha256");
        Map<String, String> expected = Files.exists(manifest) ? readManifest(manifest) : Map.of();
        if (!Files.exists(manifest)) {
            state.schemaFindings.add(Finding.warning("checksum", "manifest", "sha256", "External checksum manifest not found", manifest.toString(), "missing"));
        }
        Map<String, ChecksumRow> actualRows = new LinkedHashMap<>();
        for (FileInventoryRow inventory : state.fileInventories) {
            Path file = state.dataset.resolve(inventory.file());
            String actual = sha256(file);
            String expectedHash = expected.get(inventory.file());
            if (expectedHash == null) {
                expectedHash = expected.get(Path.of(inventory.file()).getFileName().toString());
            }
            String result;
            if (expectedHash == null) {
                result = Files.exists(manifest) ? "MISSING_IN_MANIFEST" : "NOT_CHECKED_NO_MANIFEST";
            } else if (expectedHash.equalsIgnoreCase(actual)) {
                result = "MATCH";
            } else {
                result = "MISMATCH";
                state.rawChecksumFailure = true;
                state.schemaFindings.add(Finding.critical(
                        inventory.file(),
                        "checksum",
                        "sha256",
                        "Recalculated SHA-256 differs from external manifest",
                        expectedHash,
                        actual));
            }
            ChecksumRow row = new ChecksumRow(inventory.file(), expectedHash == null ? "" : expectedHash, actual, result);
            state.checksumRows.add(row);
            actualRows.put(inventory.file(), row);
        }
        for (Map.Entry<String, String> expectedEntry : expected.entrySet()) {
            String manifestFile = expectedEntry.getKey();
            if (!actualRows.containsKey(manifestFile) && actualRows.values().stream().noneMatch(row -> row.file().equals(Path.of(manifestFile).getFileName().toString()))) {
                state.rawChecksumFailure = true;
                state.checksumRows.add(new ChecksumRow(manifestFile, expectedEntry.getValue(), "", "MANIFEST_FILE_MISSING_FROM_DATASET"));
                state.schemaFindings.add(Finding.critical(
                        manifestFile,
                        "checksum",
                        "sha256",
                        "Manifest lists a file that is absent from the dataset",
                        "present",
                        "missing"));
            }
        }
    }

    private void writeChecksumArtifacts(ValidationState state) throws IOException {
        List<String> lines = state.checksumRows.stream()
                .filter(row -> !row.actualSha256().isBlank())
                .map(row -> row.actualSha256() + "  " + row.file())
                .toList();
        Files.write(state.output.resolve("raw-file-checksums.sha256"), lines, StandardCharsets.UTF_8);
    }

    private Map<String, String> readManifest(Path manifest) throws IOException {
        Map<String, String> expected = new LinkedHashMap<>();
        for (String line : Files.readAllLines(manifest, StandardCharsets.UTF_8)) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String[] parts = trimmed.split("\\s+", 2);
            if (parts.length == 2) {
                expected.put(parts[1].trim().replace('\\', '/'), parts[0].toLowerCase(Locale.ROOT));
            }
        }
        return expected;
    }

    private Map<String, JsonNode> parseJsonFiles(ValidationState state) {
        Map<String, JsonNode> parsed = new LinkedHashMap<>();
        for (String file : REQUIRED_FILES) {
            if (!file.endsWith(".json")) {
                continue;
            }
            Path path = state.dataset.resolve(file);
            if (!Files.exists(path)) {
                continue;
            }
            try {
                String text = readUtf8Strict(path);
                JsonNode node = JSON.readTree(text);
                String expectedType = expectedTopLevelType(file);
                String actualType = topLevelType(node);
                updateFileInventory(state, file, "PRESENT_NONEMPTY", actualType, "");
                if (!expectedType.equals(actualType)) {
                    state.schemaFindings.add(Finding.critical(file, "$", "topLevelType", "Unexpected JSON top-level type", expectedType, actualType));
                }
                parsed.put(file, node);
            } catch (CharacterCodingException ex) {
                updateFileInventory(state, file, "MALFORMED", "", "Invalid UTF-8");
                state.schemaFindings.add(Finding.critical(file, "file", "utf8", "File is not valid UTF-8", "valid UTF-8", ex.getMessage()));
            } catch (Exception ex) {
                updateFileInventory(state, file, "MALFORMED", "", ex.getMessage());
                state.schemaFindings.add(Finding.critical(file, "$", "json", "JSON parse failed or contains duplicate/trailing tokens", "valid JSON", ex.getMessage()));
            }
        }
        return parsed;
    }

    private ParsedCsv parseCsvFile(ValidationState state, Path path, List<String> expectedHeaders, String artifact) throws IOException {
        if (!Files.exists(path)) {
            return new ParsedCsv(artifact, List.of(), List.of(), List.of("missing"));
        }
        String text;
        try {
            text = readUtf8Strict(path);
        } catch (CharacterCodingException ex) {
            state.schemaFindings.add(Finding.critical(artifact, "file", "utf8", "CSV file is not valid UTF-8", "valid UTF-8", ex.getMessage()));
            return new ParsedCsv(artifact, List.of(), List.of(), List.of("invalid UTF-8"));
        }
        CsvParseResult parsed = parseCsv(text);
        for (String error : parsed.errors()) {
            state.schemaFindings.add(Finding.critical(artifact, "csv", "quoting", "CSV parsing error", "valid RFC4180-style CSV", error));
        }
        if (parsed.records().isEmpty()) {
            state.schemaFindings.add(Finding.critical(artifact, "csv", "header", "CSV has no header row", String.join(",", expectedHeaders), ""));
            return new ParsedCsv(artifact, List.of(), List.of(), parsed.errors());
        }
        List<String> headers = parsed.records().getFirst();
        if (!headers.equals(expectedHeaders)) {
            state.schemaFindings.add(Finding.critical(artifact, "csv", "headers", "CSV headers do not match documented schema", String.join("|", expectedHeaders), String.join("|", headers)));
        }
        Set<String> seen = new HashSet<>();
        for (String header : headers) {
            if (!seen.add(header)) {
                state.schemaFindings.add(Finding.critical(artifact, "csv", "headers", "CSV contains duplicate header", "unique headers", header));
            }
        }
        List<Map<String, String>> rows = new ArrayList<>();
        for (int i = 1; i < parsed.records().size(); i++) {
            List<String> record = parsed.records().get(i);
            if (record.size() != headers.size()) {
                state.schemaFindings.add(Finding.critical(
                        artifact,
                        "row " + i,
                        "columnCount",
                        "CSV row has inconsistent column count",
                        Integer.toString(headers.size()),
                        Integer.toString(record.size())));
                continue;
            }
            Map<String, String> row = new LinkedHashMap<>();
            for (int j = 0; j < headers.size(); j++) {
                row.put(headers.get(j), record.get(j));
            }
            rows.add(row);
        }
        return new ParsedCsv(artifact, headers, rows, parsed.errors());
    }

    private void validateCsvRows(ValidationState state, ParsedCsv requests, ParsedCsv summaries) {
        Set<String> requestNumeric = Set.of("iteration", "request_index", "latency_ms", "http_status", "concurrency");
        Set<String> requestBoolean = Set.of("success", "duplicate");
        Set<String> requestTimestamp = Set.of("start_time", "end_time");
        Set<String> summaryInteger = Set.of(
                "total_requests", "successful_requests", "failed_requests", "minimum_latency_ms", "maximum_latency_ms",
                "distinct_payment_ids", "duplicate_responses", "conflicts", "observed_fraud_calls", "ledger_entries",
                "duplicate_ledger_effects", "prevented_duplicates");
        Set<String> summaryDouble = Set.of("success_rate", "mean_latency_ms", "median_latency_ms", "p95_latency_ms", "p99_latency_ms", "retry_amplification_factor");

        validateCsvTypedFields(state, requests, requestNumeric, requestBoolean, requestTimestamp, Map.of(
                "fraud_mode", FRAUD_MODES,
                "resilience_mode", RESILIENCE_MODES,
                "idempotency_mode", IDEMPOTENCY_MODES,
                "consumer_mode", CONSUMER_MODES,
                "consumer_fault_mode", CONSUMER_FAULT_MODES));
        validateCsvTypedFields(state, summaries, summaryInteger, Set.of(), Set.of(), Map.of("scenario_status", SUMMARY_STATUSES));
        validateCsvDoubles(state, summaries, summaryDouble);
    }

    private void validateCsvTypedFields(
            ValidationState state,
            ParsedCsv csv,
            Set<String> numericFields,
            Set<String> booleanFields,
            Set<String> timestampFields,
            Map<String, Set<String>> enumFields) {
        for (int i = 0; i < csv.rows().size(); i++) {
            Map<String, String> row = csv.rows().get(i);
            String scope = "row " + (i + 1);
            for (Map.Entry<String, String> entry : row.entrySet()) {
                String value = entry.getValue();
                if (isPlaceholder(value)) {
                    state.schemaFindings.add(Finding.critical(csv.artifact(), scope, entry.getKey(), "Placeholder value found in raw CSV", "real measured value or documented blank", value));
                }
            }
            for (String field : numericFields) {
                String value = row.get(field);
                if (NULLABLE_SUMMARY_NUMERIC_FIELDS.contains(field) && (value == null || value.isBlank())) {
                    continue;
                }
                if (!isLong(value)) {
                    state.schemaFindings.add(Finding.critical(csv.artifact(), scope, field, "Numeric CSV field is not an integer", "integer", row.get(field)));
                }
            }
            for (String field : booleanFields) {
                String value = row.get(field);
                if (!"true".equals(value) && !"false".equals(value)) {
                    state.schemaFindings.add(Finding.critical(csv.artifact(), scope, field, "Boolean CSV field is invalid", "true|false", value));
                }
            }
            for (String field : timestampFields) {
                if (!isInstant(row.get(field))) {
                    state.schemaFindings.add(Finding.critical(csv.artifact(), scope, field, "Timestamp CSV field is invalid", "ISO-8601 instant", row.get(field)));
                }
            }
            for (Map.Entry<String, Set<String>> enumField : enumFields.entrySet()) {
                String value = row.get(enumField.getKey());
                if (value != null && !value.isBlank() && !enumField.getValue().contains(value)) {
                    state.schemaFindings.add(Finding.critical(csv.artifact(), scope, enumField.getKey(), "Enum CSV field is invalid", String.join("|", enumField.getValue()), value));
                }
            }
        }
    }

    private void validateCsvDoubles(ValidationState state, ParsedCsv csv, Set<String> fields) {
        for (int i = 0; i < csv.rows().size(); i++) {
            Map<String, String> row = csv.rows().get(i);
            for (String field : fields) {
                String value = row.get(field);
                if (value == null || value.isBlank()) {
                    continue;
                }
                try {
                    Double.parseDouble(value);
                } catch (NumberFormatException ex) {
                    state.schemaFindings.add(Finding.critical(csv.artifact(), "row " + (i + 1), field, "Numeric CSV field is not a decimal", "decimal", value));
                }
            }
        }
    }

    private void validateJsonRequiredFields(ValidationState state, Map<String, JsonNode> files) {
        checkObjectFields(state, "run-metadata.json", "$", files.get("run-metadata.json"),
                List.of("runId", "startedAt", "completedAt", "startingCommit", "branch", "configuration", "serviceInfo"),
                Set.of("runId", "startedAt", "startingCommit", "branch", "configuration", "serviceInfo"));
        checkObjectFields(state, "environment.json", "$", files.get("environment.json"),
                List.of("capturedAt", "javaVersion", "javaVendor", "osName", "osVersion", "osArch", "userDir", "environment"),
                Set.of("capturedAt", "javaVersion", "javaVendor", "osName", "osVersion", "osArch", "userDir", "environment"));

        checkArrayObjectFields(state, "requests.json", files.get("requests.json"),
                List.of("runId", "scenarioId", "iteration", "requestIndex", "requestId", "idempotencyKey", "eventId",
                        "startTime", "endTime", "latencyMs", "httpStatus", "success", "paymentId", "duplicate",
                        "errorType", "errorMessage", "fraudMode", "resilienceMode", "idempotencyMode", "consumerMode",
                        "consumerFaultMode", "concurrency", "fraudServiceCallCount", "retryCount", "paymentStatus",
                        "finalOutcome", "conflictReason", "rawResponse"),
                Set.of("runId", "scenarioId", "iteration", "requestIndex", "requestId", "startTime", "endTime",
                        "latencyMs", "httpStatus", "success", "duplicate", "fraudMode", "resilienceMode",
                        "idempotencyMode", "consumerMode", "consumerFaultMode", "concurrency"));
        checkArrayObjectFields(state, "metrics-before.json", files.get("metrics-before.json"), metricFields(), Set.copyOf(metricFields()));
        checkArrayObjectFields(state, "metrics-after.json", files.get("metrics-after.json"), metricFields(), Set.copyOf(metricFields()));
        checkArrayObjectFields(state, "scenario-summary.json", files.get("scenario-summary.json"),
                List.of("runId", "scenarioId", "totalRequests", "successfulRequests", "failedRequests", "successRate",
                        "minimumLatencyMs", "maximumLatencyMs", "meanLatencyMs", "medianLatencyMs", "p95LatencyMs",
                        "p99LatencyMs", "distinctPaymentIds", "duplicateResponses", "conflicts", "observedFraudCalls",
                        "retryAmplificationFactor", "ledgerEntries", "duplicateLedgerEffects", "preventedDuplicates",
                        "scenarioStatus", "skipReason"),
                Set.of("runId", "scenarioId", "totalRequests", "successfulRequests", "failedRequests", "successRate",
                        "minimumLatencyMs", "maximumLatencyMs", "meanLatencyMs", "medianLatencyMs", "p95LatencyMs",
                        "p99LatencyMs", "distinctPaymentIds", "duplicateResponses", "conflicts", "scenarioStatus"));
        checkArrayObjectFields(state, "failures.json", files.get("failures.json"),
                List.of("runId", "scenarioId", "iteration", "requestIndex", "phase", "errorType", "errorMessage", "timestamp"),
                Set.of("runId", "scenarioId", "phase", "errorType", "timestamp"));
    }

    private List<String> metricFields() {
        return List.of("runId", "scenarioId", "phase", "capturedAt", "fraudMetrics", "paymentMetrics",
                "eventConsumerMetrics", "fraudStatus", "paymentStatus", "eventConsumerStatus");
    }

    private void checkArrayObjectFields(ValidationState state, String artifact, JsonNode array, List<String> required, Set<String> nonNull) {
        if (array == null || !array.isArray()) {
            return;
        }
        for (int i = 0; i < array.size(); i++) {
            checkObjectFields(state, artifact, "$[" + i + "]", array.get(i), required, nonNull);
        }
    }

    private void checkObjectFields(ValidationState state, String artifact, String scope, JsonNode node, List<String> required, Set<String> nonNull) {
        if (node == null || !node.isObject()) {
            return;
        }
        for (String field : required) {
            if (!node.has(field)) {
                state.missingDataRows.merge(new MissingDataKey(artifact, normalizedPath(scope + "." + field), "MISSING_FIELD", ""), 1, Integer::sum);
                state.schemaFindings.add(Finding.critical(artifact, scope, field, "Required JSON field is missing", "present", "missing"));
            } else if (nonNull.contains(field) && node.get(field).isNull()) {
                state.missingDataRows.merge(new MissingDataKey(artifact, normalizedPath(scope + "." + field), "NULL_UNEXPECTED", ""), 1, Integer::sum);
                state.schemaFindings.add(Finding.critical(artifact, scope, field, "Required JSON field is null", "non-null", "null"));
            }
        }
    }

    private void collectJsonInventories(ValidationState state, Map<String, JsonNode> files) {
        for (Map.Entry<String, JsonNode> entry : files.entrySet()) {
            collectJsonInventories(state, entry.getKey(), entry.getValue(), "$", new JsonContext("", "", "", ""));
        }
        boolean nanInRequiredMetric = state.nanRows.stream()
                .map(NanInventoryRow::metricName)
                .anyMatch(REQUIRED_SUMMARY_METRICS::contains);
        if (nanInRequiredMetric) {
            state.schemaFindings.add(Finding.critical(
                    "metrics",
                    "metric snapshots",
                    "NaN",
                    "Textual NaN occurs in a metric required for outcome summaries",
                    "usable numeric metric",
                    "textual NaN"));
        } else if (!state.nanRows.isEmpty()) {
            state.schemaFindings.add(Finding.warning(
                    "metrics",
                    "metric snapshots",
                    "NaN",
                    "Textual NaN values were preserved and inventoried",
                    "0 textual NaN values",
                    Integer.toString(state.nanRows.size())));
        }
    }

    private void collectJsonInventories(ValidationState state, String artifact, JsonNode node, String path, JsonContext context) {
        JsonContext nextContext = context;
        if (node != null && node.isObject()) {
            String scenario = textOr(context.scenarioId(), node.get("scenarioId"));
            String phase = textOr(context.phase(), node.get("phase"));
            nextContext = new JsonContext(scenario, phase, context.metricGroup(), context.metricName());
        }
        if (node == null || node.isNull()) {
            state.missingDataRows.merge(new MissingDataKey(artifact, normalizedPath(path), "NULL", context.scenarioId()), 1, Integer::sum);
            return;
        }
        if (node.isNumber() && node.decimalValue().compareTo(BigDecimal.ZERO) == 0) {
            state.missingDataRows.merge(new MissingDataKey(artifact, normalizedPath(path), "TRUE_NUMERIC_ZERO", context.scenarioId()), 1, Integer::sum);
        }
        if (node.isTextual()) {
            String text = node.asText();
            if ("NaN".equals(text)) {
                state.nanRows.add(new NanInventoryRow(artifact, path, context.metricName(), context.scenarioId(), context.phase(), context.metricGroup()));
                state.missingDataRows.merge(new MissingDataKey(artifact, normalizedPath(path), "TEXTUAL_NAN", context.scenarioId()), 1, Integer::sum);
            }
            if (isPlaceholder(text)) {
                state.schemaFindings.add(Finding.critical(artifact, path, "value", "Placeholder value found in raw JSON", "real measured value or documented blank", text));
            }
            return;
        }
        if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                collectJsonInventories(state, artifact, node.get(i), path + "[" + i + "]", nextContext);
            }
            return;
        }
        if (node.isObject()) {
            JsonContext objectContext = nextContext;
            node.fields().forEachRemaining(entry -> {
                String childName = entry.getKey();
                JsonContext childContext = objectContext;
                if ("fraudMetrics".equals(childName) || "paymentMetrics".equals(childName) || "eventConsumerMetrics".equals(childName)) {
                    childContext = new JsonContext(objectContext.scenarioId(), objectContext.phase(), childName, "");
                    collectMetricMap(state, artifact, entry.getValue(), path + "." + childName, childContext);
                } else {
                    collectJsonInventories(state, artifact, entry.getValue(), path + "." + childName, childContext);
                }
            });
        }
    }

    private void collectMetricMap(ValidationState state, String artifact, JsonNode metricMap, String path, JsonContext context) {
        if (metricMap == null || !metricMap.isObject()) {
            collectJsonInventories(state, artifact, metricMap, path, context);
            return;
        }
        metricMap.fields().forEachRemaining(entry -> {
            JsonContext metricContext = new JsonContext(context.scenarioId(), context.phase(), context.metricGroup(), entry.getKey());
            collectJsonInventories(state, artifact, entry.getValue(), path + "[\"" + entry.getKey() + "\"]", metricContext);
        });
    }

    private void compareRequestsCsvAndJson(ValidationState state, ParsedCsv requestsCsv, List<RequestObservation> requests) {
        state.requestCsvCount = requestsCsv.rows().size();
        state.requestJsonCount = requests.size();
        if (requestsCsv.rows().size() != requests.size()) {
            state.consistencyFindings.add(Finding.critical(
                    "requests.csv/requests.json",
                    "file",
                    "rowCount",
                    "Request CSV and JSON observation counts differ",
                    Integer.toString(requestsCsv.rows().size()),
                    Integer.toString(requests.size())));
        }
        Map<String, RequestObservation> jsonByRequestId = requests.stream()
                .collect(Collectors.toMap(RequestObservation::requestId, Function.identity(), (a, b) -> a, LinkedHashMap::new));
        List<FieldMapping> fields = requestFieldMappings();
        for (Map<String, String> row : requestsCsv.rows()) {
            String requestId = row.get("request_id");
            RequestObservation json = jsonByRequestId.get(requestId);
            if (json == null) {
                state.consistencyFindings.add(Finding.critical("requests.csv/requests.json", requestId, "request_id", "CSV request row has no matching JSON object", "present in JSON", "missing"));
                continue;
            }
            for (FieldMapping field : fields) {
                String csvValue = normalizeBlank(row.get(field.csvName()));
                String jsonValue = normalizeBlank(field.extractor().apply(json));
                if (!Objects.equals(csvValue, jsonValue)) {
                    state.consistencyFindings.add(Finding.critical(
                            "requests.csv/requests.json",
                            requestId,
                            field.csvName(),
                            "Field-level request mismatch",
                            csvValue,
                            jsonValue));
                }
            }
        }
    }

    private void compareSummaryCsvAndJson(ValidationState state, ParsedCsv summaryCsv, List<ScenarioSummary> summaries) {
        state.summaryCsvCount = summaryCsv.rows().size();
        state.summaryJsonCount = summaries.size();
        if (summaryCsv.rows().size() != summaries.size()) {
            state.consistencyFindings.add(Finding.critical(
                    "scenario-summary.csv/scenario-summary.json",
                    "file",
                    "rowCount",
                    "Scenario summary CSV and JSON counts differ",
                    Integer.toString(summaryCsv.rows().size()),
                    Integer.toString(summaries.size())));
        }
        Map<String, ScenarioSummary> jsonByScenario = summaries.stream()
                .collect(Collectors.toMap(ScenarioSummary::scenarioId, Function.identity(), (a, b) -> a, LinkedHashMap::new));
        List<SummaryFieldMapping> fields = summaryFieldMappings();
        for (Map<String, String> row : summaryCsv.rows()) {
            String scenarioId = row.get("scenario_id");
            ScenarioSummary json = jsonByScenario.get(scenarioId);
            if (json == null) {
                state.consistencyFindings.add(Finding.critical("scenario-summary.csv/scenario-summary.json", scenarioId, "scenario_id", "CSV summary row has no matching JSON object", "present in JSON", "missing"));
                continue;
            }
            for (SummaryFieldMapping field : fields) {
                String csvValue = normalizeBlank(row.get(field.csvName()));
                String jsonValue = normalizeBlank(field.extractor().apply(json));
                if (!valuesEqual(csvValue, jsonValue, field.numeric())) {
                    state.consistencyFindings.add(Finding.critical(
                            "scenario-summary.csv/scenario-summary.json",
                            scenarioId,
                            field.csvName(),
                            "Field-level summary mismatch",
                            csvValue,
                            jsonValue));
                }
            }
        }
    }

    private void validateIdentifiers(ValidationState state, List<RequestObservation> requests, List<ScenarioSummary> summaries, Map<String, JsonNode> jsonFiles) {
        Set<String> runIds = new LinkedHashSet<>();
        requests.stream().map(RequestObservation::runId).filter(Objects::nonNull).forEach(runIds::add);
        summaries.stream().map(ScenarioSummary::runId).filter(Objects::nonNull).forEach(runIds::add);
        JsonNode metadataRunId = jsonFiles.getOrDefault("run-metadata.json", JSON.getNodeFactory().nullNode()).path("runId");
        if (!metadataRunId.isMissingNode() && !metadataRunId.isNull()) {
            runIds.add(metadataRunId.asText());
        }
        if (runIds.size() != 1) {
            state.identifierFindings.add(Finding.critical("dataset", "run_id", "run_id", "Dataset does not contain exactly one run ID", "one", String.join("|", runIds)));
        }

        Set<String> configuredScenarios = state.scenarios.keySet();
        for (RequestObservation request : requests) {
            if (!configuredScenarios.contains(request.scenarioId())) {
                state.identifierFindings.add(Finding.critical("requests.json", request.requestId(), "scenarioId", "Request scenario ID is not configured", "configured scenario", request.scenarioId()));
            }
        }
        for (ScenarioSummary summary : summaries) {
            if (!configuredScenarios.contains(summary.scenarioId())) {
                state.identifierFindings.add(Finding.critical("scenario-summary.json", summary.scenarioId(), "scenarioId", "Summary scenario ID is not configured", "configured scenario", summary.scenarioId()));
            }
        }

        addDuplicateFindings(state, "request_id", requests.stream().map(RequestObservation::requestId).filter(Objects::nonNull).toList());

        Map<String, List<RequestObservation>> byScenarioIteration = requests.stream()
                .collect(Collectors.groupingBy(r -> r.scenarioId() + "|" + r.iteration(), LinkedHashMap::new, Collectors.toList()));
        for (Map.Entry<String, List<RequestObservation>> entry : byScenarioIteration.entrySet()) {
            List<RequestObservation> group = entry.getValue();
            ScenarioDefinition scenario = state.scenarios.get(group.getFirst().scenarioId());
            if (scenario == null) {
                continue;
            }
            Set<Integer> indexes = group.stream().map(RequestObservation::requestIndex).collect(Collectors.toCollection(TreeSetCompat::new));
            int expectedCount = scenario.getRequestCount();
            for (int i = 0; i < expectedCount; i++) {
                if (!indexes.contains(i)) {
                    state.identifierFindings.add(Finding.critical("requests.json", entry.getKey(), "requestIndex", "Request index sequence has a gap", "0.." + (expectedCount - 1), indexes.toString()));
                    break;
                }
            }
            if (indexes.size() != group.size()) {
                state.identifierFindings.add(Finding.critical("requests.json", entry.getKey(), "requestIndex", "Duplicate request index within scenario iteration", "unique", indexes.toString()));
            }
            for (RequestObservation request : group) {
                if (request.iteration() < 1 || request.iteration() > scenario.getIterations()) {
                    state.identifierFindings.add(Finding.critical("requests.json", request.requestId(), "iteration", "Request iteration is outside configured range", "1.." + scenario.getIterations(), Integer.toString(request.iteration())));
                }
                String expectedRequestId = ExperimentIds.requestId(request.runId(), scenario, request.iteration(), request.requestIndex());
                if (!expectedRequestId.equals(request.requestId())) {
                    state.identifierFindings.add(Finding.critical("requests.json", request.requestId(), "requestId", "Request ID does not match documented generation rule", expectedRequestId, request.requestId()));
                }
                String expectedKey = ExperimentIds.idempotencyKey(request.runId(), scenario, request.iteration(), request.requestIndex());
                if (!Objects.equals(normalizeBlank(expectedKey), normalizeBlank(request.idempotencyKey()))) {
                    state.identifierFindings.add(Finding.critical("requests.json", request.requestId(), "idempotencyKey", "Idempotency key does not match configured strategy", normalizeBlank(expectedKey), normalizeBlank(request.idempotencyKey())));
                }
                String expectedEvent = ExperimentIds.eventId(request.paymentId());
                if (!Objects.equals(normalizeBlank(expectedEvent), normalizeBlank(request.eventId()))) {
                    state.identifierFindings.add(Finding.critical("requests.json", request.requestId(), "eventId", "Event ID does not match payment ID derivation rule", normalizeBlank(expectedEvent), normalizeBlank(request.eventId())));
                }
            }
        }

        Map<String, List<RequestObservation>> keyedRequests = requests.stream()
                .filter(r -> r.idempotencyKey() != null && !r.idempotencyKey().isBlank())
                .collect(Collectors.groupingBy(RequestObservation::idempotencyKey, LinkedHashMap::new, Collectors.toList()));
        for (Map.Entry<String, List<RequestObservation>> entry : keyedRequests.entrySet()) {
            Set<String> scenarios = entry.getValue().stream().map(RequestObservation::scenarioId).collect(Collectors.toSet());
            if (scenarios.size() > 1) {
                state.identifierFindings.add(Finding.critical("requests.json", entry.getKey(), "idempotencyKey", "Idempotency key reused across scenarios", "single scenario scope", String.join("|", scenarios)));
            }
            RequestObservation first = entry.getValue().getFirst();
            ScenarioDefinition scenario = state.scenarios.get(first.scenarioId());
            if (scenario != null && scenario.getIdempotencyKeyStrategy() == IdempotencyKeyStrategy.UNIQUE_PER_REQUEST && entry.getValue().size() > 1) {
                state.identifierFindings.add(Finding.critical("requests.json", entry.getKey(), "idempotencyKey", "Unique-per-request idempotency key was reused", "unique", Integer.toString(entry.getValue().size())));
            }
        }

        Map<String, List<RequestObservation>> byEvent = requests.stream()
                .filter(r -> r.eventId() != null && !r.eventId().isBlank())
                .collect(Collectors.groupingBy(RequestObservation::eventId, LinkedHashMap::new, Collectors.toList()));
        for (Map.Entry<String, List<RequestObservation>> entry : byEvent.entrySet()) {
            Set<String> paymentIds = entry.getValue().stream().map(RequestObservation::paymentId).filter(Objects::nonNull).collect(Collectors.toSet());
            Set<String> scenarios = entry.getValue().stream().map(RequestObservation::scenarioId).collect(Collectors.toSet());
            if (paymentIds.size() > 1 || scenarios.size() > 1) {
                state.identifierFindings.add(Finding.critical("requests.json", entry.getKey(), "eventId", "Duplicate event ID has contradictory payment or scenario records", "single payment and scenario", "payments=" + paymentIds + "; scenarios=" + scenarios));
            } else if (entry.getValue().size() > 1) {
                state.identifierFindings.add(Finding.info("requests.json", entry.getKey(), "eventId", "Duplicate event ID repeats the same payment context", "single or consistent duplicate", Integer.toString(entry.getValue().size())));
            }
        }
    }

    private String validateTemporalIntegrity(
            ValidationState state,
            List<RequestObservation> requests,
            List<MetricSnapshot> beforeSnapshots,
            List<MetricSnapshot> afterSnapshots,
            JsonNode metadata) {
        Instant started = parseInstant(metadata == null ? null : metadata.path("startedAt").asText(null));
        Instant completed = parseInstant(metadata == null ? null : metadata.path("completedAt").asText(null));
        for (RequestObservation request : requests) {
            if (request.startTime() == null || request.endTime() == null) {
                state.temporalFindings.add(Finding.critical("requests.json", request.requestId(), "timestamp", "Request timestamp is missing", "start and end timestamps", "missing"));
                continue;
            }
            if (request.endTime().isBefore(request.startTime())) {
                state.temporalFindings.add(Finding.critical("requests.json", request.requestId(), "endTime", "Request end time is before start time", "end >= start", request.startTime() + " > " + request.endTime()));
            }
            if (request.latencyMs() < 0) {
                state.temporalFindings.add(Finding.critical("requests.json", request.requestId(), "latencyMs", "Request latency is negative", ">= 0", Long.toString(request.latencyMs())));
            }
            long derivedLatency = Duration.between(request.startTime(), request.endTime()).toMillis();
            long diff = Math.abs(derivedLatency - request.latencyMs());
            if (diff > 1) {
                state.temporalFindings.add(Finding.warning("requests.json", request.requestId(), "latencyMs", "Timestamp-derived duration differs from recorded latency beyond 1 ms tolerance", Long.toString(derivedLatency), Long.toString(request.latencyMs())));
            }
            if (started != null && request.startTime().isBefore(started)) {
                state.temporalFindings.add(Finding.warning("requests.json", request.requestId(), "startTime", "Request starts before run metadata start", started.toString(), request.startTime().toString()));
            }
            if (completed != null && request.endTime().isAfter(completed)) {
                state.temporalFindings.add(Finding.warning("requests.json", request.requestId(), "endTime", "Request ends after run metadata completion", completed.toString(), request.endTime().toString()));
            }
        }

        Map<String, Integer> scenarioOrder = new LinkedHashMap<>();
        int index = 0;
        for (String scenarioId : state.scenarios.keySet()) {
            scenarioOrder.put(scenarioId, index++);
        }
        int lastOrder = -1;
        for (String scenarioId : requests.stream()
                .sorted(Comparator.comparing(RequestObservation::startTime))
                .map(RequestObservation::scenarioId)
                .distinct()
                .toList()) {
            int order = scenarioOrder.getOrDefault(scenarioId, Integer.MAX_VALUE);
            if (order < lastOrder) {
                state.temporalFindings.add(Finding.warning("requests.json", scenarioId, "scenario_order", "Scenario request ordering is not YAML-order plausible", "nondecreasing YAML order", scenarioId));
            }
            lastOrder = Math.max(lastOrder, order);
        }

        Map<String, List<RequestObservation>> byScenario = requests.stream()
                .collect(Collectors.groupingBy(RequestObservation::scenarioId, LinkedHashMap::new, Collectors.toList()));
        for (Map.Entry<String, List<RequestObservation>> entry : byScenario.entrySet()) {
            Map<Integer, List<RequestObservation>> byIteration = entry.getValue().stream()
                    .collect(Collectors.groupingBy(RequestObservation::iteration, TreeMap::new, Collectors.toList()));
            Instant previousEnd = null;
            for (Map.Entry<Integer, List<RequestObservation>> iteration : byIteration.entrySet()) {
                Instant minStart = iteration.getValue().stream().map(RequestObservation::startTime).min(Comparator.naturalOrder()).orElse(null);
                Instant maxEnd = iteration.getValue().stream().map(RequestObservation::endTime).max(Comparator.naturalOrder()).orElse(null);
                if (previousEnd != null && minStart != null && minStart.isBefore(previousEnd)) {
                    state.temporalFindings.add(Finding.warning("requests.json", entry.getKey(), "iteration", "Scenario iterations overlap in client-observed time", "iteration start >= previous iteration end", "iteration=" + iteration.getKey()));
                }
                previousEnd = maxEnd;
            }
        }

        Map<String, MetricSnapshot> beforeByScenario = latestByScenario(beforeSnapshots);
        Map<String, MetricSnapshot> afterByScenario = latestByScenario(afterSnapshots);
        for (String scenarioId : state.scenarios.keySet()) {
            MetricSnapshot before = beforeByScenario.get(scenarioId);
            MetricSnapshot after = afterByScenario.get(scenarioId);
            if (before != null && after != null && before.capturedAt() != null && after.capturedAt() != null && after.capturedAt().isBefore(before.capturedAt())) {
                state.temporalFindings.add(Finding.critical("metrics", scenarioId, "capturedAt", "After metric snapshot precedes before snapshot", before.capturedAt().toString(), after.capturedAt().toString()));
            }
        }

        return state.temporalFindings.stream().noneMatch(Finding::isCritical) ? "PASSED" : "FAILED";
    }

    private String validateProtocolCoverage(ValidationState state, List<RequestObservation> requests, List<ScenarioSummary> summaries, JsonNode metadata) {
        Map<String, ScenarioSummary> summariesByScenario = summaries.stream()
                .collect(Collectors.toMap(ScenarioSummary::scenarioId, Function.identity(), (a, b) -> a, LinkedHashMap::new));
        Map<String, List<RequestObservation>> requestsByScenario = requests.stream()
                .collect(Collectors.groupingBy(RequestObservation::scenarioId, LinkedHashMap::new, Collectors.toList()));
        int passed = 0;
        int failed = 0;
        int skipped = 0;
        int missing = 0;
        for (ScenarioDefinition scenario : state.scenarios.values()) {
            ScenarioSummary summary = summariesByScenario.get(scenario.getScenarioId());
            String status = summary == null ? "MISSING_FROM_RESULTS" : summary.scenarioStatus().name();
            if ("PASSED".equals(status)) {
                passed++;
            } else if ("FAILED".equals(status)) {
                failed++;
            } else if ("SKIPPED".equals(status)) {
                skipped++;
            } else {
                missing++;
                state.consistencyFindings.add(Finding.critical("scenario-summary.json", scenario.getScenarioId(), "scenarioStatus", "Configured scenario is missing from results", "PASSED|FAILED|SKIPPED", "MISSING_FROM_RESULTS"));
            }
            List<RequestObservation> scenarioRequests = requestsByScenario.getOrDefault(scenario.getScenarioId(), List.of());
            Set<Integer> iterations = scenarioRequests.stream().map(RequestObservation::iteration).collect(Collectors.toCollection(TreeSetCompat::new));
            if (summary != null && summary.scenarioStatus() != ScenarioStatus.SKIPPED) {
                Set<Integer> expectedIterations = new LinkedHashSet<>();
                for (int i = 1; i <= scenario.getIterations(); i++) {
                    expectedIterations.add(i);
                }
                if (!iterations.equals(expectedIterations)) {
                    state.consistencyFindings.add(Finding.critical("requests.json", scenario.getScenarioId(), "iteration", "Measured iterations do not match configuration", expectedIterations.toString(), iterations.toString()));
                }
                int expectedRows = scenario.getIterations() * scenario.getRequestCount();
                if (scenarioRequests.size() != expectedRows) {
                    state.consistencyFindings.add(Finding.critical("requests.json", scenario.getScenarioId(), "requestCount", "Request row count does not match configured iterations and request count", Integer.toString(expectedRows), Integer.toString(scenarioRequests.size())));
                }
            }
            if (summary != null && summary.scenarioStatus() == ScenarioStatus.SKIPPED) {
                if (summary.skipReason() == null || summary.skipReason().isBlank()) {
                    state.consistencyFindings.add(Finding.critical("scenario-summary.json", scenario.getScenarioId(), "skipReason", "Skipped scenario has no concrete reason", "nonblank reason", ""));
                }
                state.missingDataRows.merge(new MissingDataKey("scenario-summary.json", "$.skipReason", "SKIPPED_VALUE", scenario.getScenarioId()), 1, Integer::sum);
                for (String zeroField : List.of("totalRequests", "successfulRequests", "failedRequests", "minimumLatencyMs", "maximumLatencyMs", "meanLatencyMs", "medianLatencyMs", "p95LatencyMs", "p99LatencyMs")) {
                    state.missingDataFindings.add(Finding.warning("scenario-summary.json", scenario.getScenarioId(), zeroField, "Skipped scenario summary contains protocol-defined zero; treat as skipped/unavailable rather than measured zero", "skipped", "0"));
                }
            }
            for (RequestObservation request : scenarioRequests) {
                compareMode(state, request.requestId(), "fraudMode", scenario.getFraudMode(), request.fraudMode());
                compareMode(state, request.requestId(), "resilienceMode", scenario.getResilienceMode(), request.resilienceMode());
                compareMode(state, request.requestId(), "idempotencyMode", scenario.getIdempotencyMode(), request.idempotencyMode());
                compareMode(state, request.requestId(), "consumerMode", scenario.getConsumerMode(), request.consumerMode());
                compareMode(state, request.requestId(), "consumerFaultMode", scenario.getConsumerFaultMode(), request.consumerFaultMode());
                if (request.concurrency() != scenario.getConcurrency()) {
                    state.consistencyFindings.add(Finding.critical("requests.json", request.requestId(), "concurrency", "Recorded concurrency does not match configuration", Integer.toString(scenario.getConcurrency()), Integer.toString(request.concurrency())));
                }
            }
            state.scenarioCoverageRows.add(new ScenarioCoverageRow(
                    scenario.getScenarioId(),
                    scenario.getFamily().name(),
                    nullToEmpty(scenario.getComparisonGroup()),
                    scenario.getIterations(),
                    scenario.getRequestCount(),
                    scenario.getConcurrency(),
                    scenario.isDockerOnly(),
                    scenario.isRequiresExternalRestart(),
                    status,
                    scenarioRequests.size(),
                    summary == null ? "" : nullToEmpty(summary.skipReason()),
                    iterations.stream().map(String::valueOf).collect(Collectors.joining("|"))));
        }

        validateMetadataConfiguration(state, metadata);
        state.protocolStatusCounts = new ProtocolStatusCounts(passed, failed, skipped, missing);
        return state.consistencyFindings.stream().noneMatch(Finding::isCritical) ? "PASSED" : "FAILED";
    }

    private void compareMode(ValidationState state, String scope, String field, String expected, String actual) {
        if (!Objects.equals(expected, actual)) {
            state.consistencyFindings.add(Finding.critical("requests.json", scope, field, "Recorded scenario mode does not match configuration", expected, actual));
        }
    }

    private void validateMetadataConfiguration(ValidationState state, JsonNode metadata) {
        if (metadata == null) {
            return;
        }
        Map<String, JsonNode> metadataScenarios = new LinkedHashMap<>();
        JsonNode configured = metadata.path("configuration").path("scenarios");
        if (configured.isArray()) {
            for (JsonNode node : configured) {
                metadataScenarios.put(node.path("scenarioId").asText(), node);
            }
        }
        for (ScenarioDefinition scenario : state.scenarios.values()) {
            JsonNode node = metadataScenarios.get(scenario.getScenarioId());
            if (node == null) {
                state.identifierFindings.add(Finding.critical("run-metadata.json", scenario.getScenarioId(), "configuration.scenarios", "Run metadata is missing configured scenario", "present", "missing"));
                continue;
            }
            compareMetadataField(state, scenario.getScenarioId(), "family", scenario.getFamily().name(), node.path("family").asText(""));
            compareMetadataField(state, scenario.getScenarioId(), "comparisonGroup", nullToEmpty(scenario.getComparisonGroup()), node.path("comparisonGroup").asText(""));
            compareMetadataField(state, scenario.getScenarioId(), "fraudMode", scenario.getFraudMode(), node.path("fraudMode").asText(""));
            compareMetadataField(state, scenario.getScenarioId(), "resilienceMode", scenario.getResilienceMode(), node.path("resilienceMode").asText(""));
            compareMetadataField(state, scenario.getScenarioId(), "idempotencyMode", scenario.getIdempotencyMode(), node.path("idempotencyMode").asText(""));
            compareMetadataField(state, scenario.getScenarioId(), "consumerMode", scenario.getConsumerMode(), node.path("consumerMode").asText(""));
            compareMetadataField(state, scenario.getScenarioId(), "consumerFaultMode", scenario.getConsumerFaultMode(), node.path("consumerFaultMode").asText(""));
            compareMetadataField(state, scenario.getScenarioId(), "requestCount", Integer.toString(scenario.getRequestCount()), node.path("requestCount").asText(""));
            compareMetadataField(state, scenario.getScenarioId(), "concurrency", Integer.toString(scenario.getConcurrency()), node.path("concurrency").asText(""));
            compareMetadataField(state, scenario.getScenarioId(), "iterations", Integer.toString(scenario.getIterations()), node.path("iterations").asText(""));
            compareMetadataField(state, scenario.getScenarioId(), "dockerOnly", Boolean.toString(scenario.isDockerOnly()), node.path("dockerOnly").asText(""));
        }
    }

    private void compareMetadataField(ValidationState state, String scenarioId, String field, String expected, String actual) {
        if (!Objects.equals(expected, actual)) {
            state.identifierFindings.add(Finding.critical("run-metadata.json", scenarioId, field, "Metadata configuration differs from validation config", expected, actual));
        }
    }

    private String recalculateSummaries(
            ValidationState state,
            List<RequestObservation> requests,
            List<ScenarioSummary> recordedSummaries,
            List<MetricSnapshot> beforeSnapshots,
            List<MetricSnapshot> afterSnapshots) {
        Map<String, List<RequestObservation>> requestsByScenario = requests.stream()
                .collect(Collectors.groupingBy(RequestObservation::scenarioId, LinkedHashMap::new, Collectors.toList()));
        Map<String, ScenarioSummary> recordedByScenario = recordedSummaries.stream()
                .collect(Collectors.toMap(ScenarioSummary::scenarioId, Function.identity(), (a, b) -> a, LinkedHashMap::new));
        Map<String, MetricSnapshot> beforeByScenario = latestByScenario(beforeSnapshots);
        Map<String, MetricSnapshot> afterByScenario = latestByScenario(afterSnapshots);
        ScenarioSummarizer summarizer = new ScenarioSummarizer();

        for (ScenarioDefinition scenario : state.scenarios.values()) {
            ScenarioSummary recorded = recordedByScenario.get(scenario.getScenarioId());
            if (recorded == null) {
                continue;
            }
            MetricSnapshot before = beforeByScenario.getOrDefault(scenario.getScenarioId(), MetricSnapshots.empty(recorded.runId(), scenario.getScenarioId(), "missing-before"));
            MetricSnapshot after = afterByScenario.getOrDefault(scenario.getScenarioId(), MetricSnapshots.empty(recorded.runId(), scenario.getScenarioId(), "missing-after"));
            ScenarioSummary recomputed = summarizer.summarize(
                    recorded.runId(),
                    scenario.getScenarioId(),
                    requestsByScenario.getOrDefault(scenario.getScenarioId(), List.of()),
                    before,
                    after,
                    recorded.scenarioStatus(),
                    recorded.skipReason());
            compareSummaryField(state, scenario.getScenarioId(), "total_requests", recorded.totalRequests(), recomputed.totalRequests());
            compareSummaryField(state, scenario.getScenarioId(), "successful_requests", recorded.successfulRequests(), recomputed.successfulRequests());
            compareSummaryField(state, scenario.getScenarioId(), "failed_requests", recorded.failedRequests(), recomputed.failedRequests());
            compareSummaryField(state, scenario.getScenarioId(), "success_rate", recorded.successRate(), recomputed.successRate());
            compareSummaryField(state, scenario.getScenarioId(), "minimum_latency_ms", recorded.minimumLatencyMs(), recomputed.minimumLatencyMs());
            compareSummaryField(state, scenario.getScenarioId(), "maximum_latency_ms", recorded.maximumLatencyMs(), recomputed.maximumLatencyMs());
            compareSummaryField(state, scenario.getScenarioId(), "mean_latency_ms", recorded.meanLatencyMs(), recomputed.meanLatencyMs());
            compareSummaryField(state, scenario.getScenarioId(), "median_latency_ms", recorded.medianLatencyMs(), recomputed.medianLatencyMs());
            compareSummaryField(state, scenario.getScenarioId(), "p95_latency_ms", recorded.p95LatencyMs(), recomputed.p95LatencyMs());
            compareSummaryField(state, scenario.getScenarioId(), "p99_latency_ms", recorded.p99LatencyMs(), recomputed.p99LatencyMs());
            compareSummaryField(state, scenario.getScenarioId(), "distinct_payment_ids", recorded.distinctPaymentIds(), recomputed.distinctPaymentIds());
            compareSummaryField(state, scenario.getScenarioId(), "duplicate_responses", recorded.duplicateResponses(), recomputed.duplicateResponses());
            compareSummaryField(state, scenario.getScenarioId(), "conflicts", recorded.conflicts(), recomputed.conflicts());
            compareSummaryField(state, scenario.getScenarioId(), "observed_fraud_calls", recorded.observedFraudCalls(), recomputed.observedFraudCalls());
            compareSummaryField(state, scenario.getScenarioId(), "retry_amplification_factor", recorded.retryAmplificationFactor(), recomputed.retryAmplificationFactor());
            compareSummaryField(state, scenario.getScenarioId(), "ledger_entries", recorded.ledgerEntries(), recomputed.ledgerEntries());
            compareSummaryField(state, scenario.getScenarioId(), "duplicate_ledger_effects", recorded.duplicateLedgerEffects(), recomputed.duplicateLedgerEffects());
            compareSummaryField(state, scenario.getScenarioId(), "prevented_duplicates", recorded.preventedDuplicates(), recomputed.preventedDuplicates());
        }
        return state.summaryRecalculationRows.stream().allMatch(row -> !"CRITICAL".equals(row.severity())) ? "PASSED" : "FAILED";
    }

    private void compareSummaryField(ValidationState state, String scenarioId, String field, Number recorded, Number recomputed) {
        double absoluteDifference;
        String severity;
        if (recorded == null && recomputed == null) {
            absoluteDifference = 0D;
            severity = "INFO";
        } else if (recorded == null || recomputed == null) {
            absoluteDifference = Double.NaN;
            severity = "CRITICAL";
        } else {
            absoluteDifference = Math.abs(recorded.doubleValue() - recomputed.doubleValue());
            severity = absoluteDifference <= 0.000001D ? "INFO" : "CRITICAL";
        }
        state.summaryRecalculationRows.add(new SummaryRecalculationRow(
                scenarioId,
                field,
                numberToString(recorded),
                numberToString(recomputed),
                Double.isNaN(absoluteDifference) ? "NaN" : doubleToString(absoluteDifference),
                severity));
        if ("CRITICAL".equals(severity)) {
            state.consistencyFindings.add(Finding.critical("scenario-summary", scenarioId, field, "Recorded summary materially contradicts recomputed value", numberToString(recomputed), numberToString(recorded)));
        }
    }

    private void validateMetricsMissingBetweenSnapshots(ValidationState state, List<MetricSnapshot> beforeSnapshots, List<MetricSnapshot> afterSnapshots) {
        Map<String, MetricSnapshot> beforeByScenario = latestByScenario(beforeSnapshots);
        Map<String, MetricSnapshot> afterByScenario = latestByScenario(afterSnapshots);
        for (String scenarioId : state.scenarios.keySet()) {
            MetricSnapshot before = beforeByScenario.get(scenarioId);
            MetricSnapshot after = afterByScenario.get(scenarioId);
            if (before == null || after == null) {
                continue;
            }
            compareMetricNames(state, scenarioId, "fraudMetrics", before.fraudMetrics().keySet(), after.fraudMetrics().keySet());
            compareMetricNames(state, scenarioId, "paymentMetrics", before.paymentMetrics().keySet(), after.paymentMetrics().keySet());
            compareMetricNames(state, scenarioId, "eventConsumerMetrics", before.eventConsumerMetrics().keySet(), after.eventConsumerMetrics().keySet());
        }
    }

    private void compareMetricNames(ValidationState state, String scenarioId, String metricGroup, Set<String> before, Set<String> after) {
        for (String metric : before) {
            if (!after.contains(metric)) {
                state.missingDataFindings.add(Finding.warning("metrics", scenarioId, metricGroup, "Metric present before scenario is absent after scenario", metric, "missing after"));
            }
        }
        for (String metric : after) {
            if (!before.contains(metric)) {
                state.missingDataFindings.add(Finding.warning("metrics", scenarioId, metricGroup, "Metric absent before scenario is present after scenario", "missing before", metric));
            }
        }
    }

    private ValidationSummary buildSummary(
            ValidationState state,
            String runId,
            int requestCount,
            int scenarioCount,
            int iterationCount,
            String jsonResult,
            String csvResult,
            String identifierResult,
            String temporalResult,
            String consistencyResult,
            String summaryResult,
            String protocolResult,
            String missingResult) {
        int critical = allFindings(state).stream().filter(Finding::isCritical).mapToInt(f -> 1).sum();
        int warnings = allFindings(state).stream().filter(Finding::isWarning).mapToInt(f -> 1).sum();
        int info = allFindings(state).stream().filter(Finding::isInfo).mapToInt(f -> 1).sum();
        String checksumResult = state.rawChecksumFailure ? "FAILED" : state.checksumRows.stream().allMatch(row -> "MATCH".equals(row.result()) || "NOT_CHECKED_NO_MANIFEST".equals(row.result())) ? "PASSED" : "FAILED";
        boolean nanInRequiredMetric = state.nanRows.stream().map(NanInventoryRow::metricName).anyMatch(REQUIRED_SUMMARY_METRICS::contains);
        String recommendation;
        if (critical > 0 || state.rawChecksumFailure || nanInRequiredMetric) {
            recommendation = "REJECT_AND_RERUN";
        } else if (warnings > 0 || !state.nanRows.isEmpty()) {
            recommendation = "ACCEPT_WITH_WARNINGS";
        } else {
            recommendation = "ACCEPT_FOR_FULL_MATRIX";
        }
        return new ValidationSummary(
                state.dataset.toString(),
                state.config.toString(),
                runId == null ? "" : runId,
                checksumResult,
                requestCount,
                scenarioCount,
                state.scenarios.size(),
                iterationCount,
                state.nanRows.size(),
                state.nanRows.stream().collect(Collectors.groupingBy(NanInventoryRow::file, LinkedHashMap::new, Collectors.counting())),
                state.missingDataRows.entrySet().stream().filter(e -> e.getKey().type().startsWith("NULL")).mapToInt(Map.Entry::getValue).sum(),
                state.missingDataRows.entrySet().stream().filter(e -> e.getKey().type().equals("MISSING_FIELD")).mapToInt(Map.Entry::getValue).sum(),
                critical,
                warnings,
                info,
                checksumResult,
                jsonResult,
                csvResult,
                identifierResult,
                temporalResult,
                consistencyResult,
                summaryResult,
                protocolResult,
                missingResult,
                recommendation,
                state.rawChecksumFailure);
    }

    private void writeAllArtifacts(ValidationState state, ValidationSummary summary) throws IOException {
        writeFileInventory(state);
        writeChecksumCsv(state);
        writeFindingsCsv(state.output.resolve("schema-findings.csv"), state.schemaFindings);
        writeFindingsCsv(state.output.resolve("consistency-findings.csv"), state.consistencyFindings);
        writeFindingsCsv(state.output.resolve("identifier-findings.csv"), state.identifierFindings);
        writeFindingsCsv(state.output.resolve("temporal-findings.csv"), state.temporalFindings);
        writeFindingsCsv(state.output.resolve("missing-data-findings.csv"), missingDataRows(state));
        writeNanInventory(state);
        writeScenarioCoverage(state);
        writeSummaryRecalculation(state);
        OUTPUT_JSON.writeValue(state.output.resolve("validation-summary.json").toFile(), summary);
        writeReport(state, summary);
    }

    private void writeFileInventory(ValidationState state) throws IOException {
        writeCsv(state.output.resolve("file-inventory.csv"),
                List.of("file", "role", "size_bytes", "classification", "top_level_type", "notes"),
                state.fileInventories.stream()
                        .sorted(Comparator.comparing(FileInventoryRow::file))
                        .map(row -> List.of(row.file(), row.role(), row.sizeBytes(), row.classification(), row.topLevelType(), row.notes()))
                        .toList());
    }

    private void writeChecksumCsv(ValidationState state) throws IOException {
        writeCsv(state.output.resolve("checksum-verification.csv"),
                List.of("file", "expected_sha256", "actual_sha256", "result"),
                state.checksumRows.stream()
                        .map(row -> List.of(row.file(), row.expectedSha256(), row.actualSha256(), row.result()))
                        .toList());
    }

    private void writeFindingsCsv(Path path, List<Finding> findings) throws IOException {
        writeCsv(path,
                List.of("severity", "artifact", "scope", "field", "message", "expected", "actual"),
                findings.stream()
                        .map(f -> List.of(f.severity(), f.artifact(), f.scope(), f.field(), f.message(), f.expected(), f.actual()))
                        .toList());
    }

    private List<Finding> missingDataRows(ValidationState state) {
        List<Finding> findings = new ArrayList<>(state.missingDataFindings);
        state.missingDataRows.forEach((key, count) -> findings.add(Finding.info(
                key.file(),
                key.context().isBlank() ? key.path() : key.context(),
                key.type(),
                "Missing/null/NaN/zero inventory count",
                "inventory",
                Integer.toString(count))));
        return findings;
    }

    private void writeNanInventory(ValidationState state) throws IOException {
        writeCsv(state.output.resolve("nan-inventory.csv"),
                List.of("file", "json_path", "metric_name", "scenario_id", "snapshot_phase", "metric_group"),
                state.nanRows.stream()
                        .map(row -> List.of(row.file(), row.jsonPath(), row.metricName(), row.scenarioId(), row.snapshotPhase(), row.metricGroup()))
                        .toList());
    }

    private void writeScenarioCoverage(ValidationState state) throws IOException {
        writeCsv(state.output.resolve("scenario-coverage.csv"),
                List.of("scenario_id", "family", "comparison_group", "configured_iterations", "configured_request_count",
                        "configured_concurrency", "docker_only", "requires_external_restart", "summary_status", "request_rows",
                        "skip_reason", "observed_iterations"),
                state.scenarioCoverageRows.stream()
                        .map(row -> List.of(
                                row.scenarioId(), row.family(), row.comparisonGroup(), row.configuredIterations(),
                                row.configuredRequestCount(), row.configuredConcurrency(), row.dockerOnly(),
                                row.requiresExternalRestart(), row.summaryStatus(), row.requestRows(), row.skipReason(),
                                row.observedIterations()))
                        .toList());
    }

    private void writeSummaryRecalculation(ValidationState state) throws IOException {
        writeCsv(state.output.resolve("summary-recalculation.csv"),
                List.of("scenario", "field", "recorded_value", "recomputed_value", "absolute_difference", "severity"),
                state.summaryRecalculationRows.stream()
                        .map(row -> List.of(row.scenario(), row.field(), row.recordedValue(), row.recomputedValue(), row.absoluteDifference(), row.severity()))
                        .toList());
    }

    private void writeReport(ValidationState state, ValidationSummary summary) throws IOException {
        List<String> critical = allFindings(state).stream().filter(Finding::isCritical).map(Finding::toReportLine).toList();
        List<String> warnings = allFindings(state).stream().filter(Finding::isWarning).map(Finding::toReportLine).toList();
        List<String> info = allFindings(state).stream().filter(Finding::isInfo).limit(50).map(Finding::toReportLine).toList();
        Set<String> nanMetrics = state.nanRows.stream()
                .map(NanInventoryRow::metricName)
                .filter(value -> value != null && !value.isBlank())
                .collect(Collectors.toCollection(LinkedHashSet::new));

        List<String> lines = new ArrayList<>();
        lines.add("# Pilot Dataset Validation Report");
        lines.add("");
        lines.add("Run ID: " + summary.runId());
        lines.add("Dataset path: " + summary.datasetPath());
        lines.add("Protocol config: " + summary.configPath());
        lines.add("Recommendation: " + summary.recommendation());
        lines.add("");
        lines.add("## Validation Summary");
        lines.add("");
        lines.add("- Checksum result: " + summary.checksumResult());
        lines.add("- Files validated: " + REQUIRED_FILES.size());
        lines.add("- Request count: " + summary.requestCount());
        lines.add("- Scenario count: " + summary.scenarioCount() + " of " + summary.configuredScenarioCount() + " configured");
        lines.add("- Iteration coverage: " + summary.iterationCoverage());
        lines.add("- JSON validation: " + summary.jsonValidation());
        lines.add("- CSV validation: " + summary.csvValidation());
        lines.add("- Identifier integrity: " + summary.identifierIntegrity());
        lines.add("- Temporal integrity: " + summary.temporalIntegrity());
        lines.add("- Cross-file consistency: " + summary.crossFileConsistency());
        lines.add("- Summary recalculation: " + summary.summaryRecalculation());
        lines.add("- Protocol compliance: " + summary.protocolCompliance());
        lines.add("- Null values inventoried: " + summary.nullValueCount());
        lines.add("- Missing fields inventoried: " + summary.missingFieldCount());
        lines.add("- Textual NaN count: " + summary.textualNanCount());
        lines.add("- Textual NaN affected metrics: " + String.join(", ", nanMetrics));
        lines.add("");
        lines.add("## Critical Issues");
        lines.add("");
        appendFindingLines(lines, critical, "No critical issues found.");
        lines.add("");
        lines.add("## Warnings");
        lines.add("");
        appendFindingLines(lines, warnings, "No warnings found.");
        lines.add("");
        lines.add("## Informational Findings");
        lines.add("");
        appendFindingLines(lines, info, "No informational findings recorded.");
        lines.add("");
        lines.add("## Artifacts");
        lines.add("");
        for (String artifact : validationArtifacts()) {
            lines.add("- " + artifact);
        }
        lines.add("");
        lines.add("No scientific conclusions are drawn in this validation report.");
        Files.write(state.output.resolve("DATASET_VALIDATION_REPORT.md"), lines, StandardCharsets.UTF_8);
    }

    private void appendFindingLines(List<String> lines, List<String> findings, String emptyMessage) {
        if (findings.isEmpty()) {
            lines.add(emptyMessage);
            return;
        }
        for (String finding : findings) {
            lines.add("- " + finding);
        }
    }

    private List<String> validationArtifacts() {
        return List.of(
                "DATASET_VALIDATION_REPORT.md",
                "validation-summary.json",
                "file-inventory.csv",
                "checksum-verification.csv",
                "schema-findings.csv",
                "consistency-findings.csv",
                "identifier-findings.csv",
                "temporal-findings.csv",
                "missing-data-findings.csv",
                "nan-inventory.csv",
                "scenario-coverage.csv",
                "summary-recalculation.csv",
                "raw-file-checksums.sha256");
    }

    private List<Finding> allFindings(ValidationState state) {
        List<Finding> all = new ArrayList<>();
        all.addAll(state.schemaFindings);
        all.addAll(state.consistencyFindings);
        all.addAll(state.identifierFindings);
        all.addAll(state.temporalFindings);
        all.addAll(state.missingDataFindings);
        return all;
    }

    private <T> List<T> convertList(JsonNode node, TypeReference<List<T>> type) {
        if (node == null || !node.isArray()) {
            return List.of();
        }
        return JSON.convertValue(node, type);
    }

    private Map<String, MetricSnapshot> latestByScenario(List<MetricSnapshot> snapshots) {
        Map<String, MetricSnapshot> result = new LinkedHashMap<>();
        for (MetricSnapshot snapshot : snapshots) {
            result.put(snapshot.scenarioId(), snapshot);
        }
        return result;
    }

    private void addDuplicateFindings(ValidationState state, String field, List<String> values) {
        Set<String> seen = new HashSet<>();
        Set<String> duplicates = values.stream().filter(value -> !seen.add(value)).collect(Collectors.toCollection(LinkedHashSet::new));
        for (String duplicate : duplicates) {
            state.identifierFindings.add(Finding.critical("requests.json", duplicate, field, "Duplicate identifier found", "unique", duplicate));
        }
    }

    private List<FieldMapping> requestFieldMappings() {
        return List.of(
                new FieldMapping("run_id", r -> r.runId()),
                new FieldMapping("scenario_id", r -> r.scenarioId()),
                new FieldMapping("iteration", r -> Integer.toString(r.iteration())),
                new FieldMapping("request_index", r -> Integer.toString(r.requestIndex())),
                new FieldMapping("request_id", r -> r.requestId()),
                new FieldMapping("idempotency_key", r -> r.idempotencyKey()),
                new FieldMapping("event_id", r -> r.eventId()),
                new FieldMapping("start_time", r -> r.startTime() == null ? null : r.startTime().toString()),
                new FieldMapping("end_time", r -> r.endTime() == null ? null : r.endTime().toString()),
                new FieldMapping("latency_ms", r -> Long.toString(r.latencyMs())),
                new FieldMapping("http_status", r -> Integer.toString(r.httpStatus())),
                new FieldMapping("success", r -> Boolean.toString(r.success())),
                new FieldMapping("payment_id", r -> r.paymentId()),
                new FieldMapping("duplicate", r -> Boolean.toString(r.duplicate())),
                new FieldMapping("error_type", r -> r.errorType()),
                new FieldMapping("error_message", r -> r.errorMessage()),
                new FieldMapping("fraud_mode", r -> r.fraudMode()),
                new FieldMapping("resilience_mode", r -> r.resilienceMode()),
                new FieldMapping("idempotency_mode", r -> r.idempotencyMode()),
                new FieldMapping("consumer_mode", r -> r.consumerMode()),
                new FieldMapping("consumer_fault_mode", r -> r.consumerFaultMode()),
                new FieldMapping("concurrency", r -> Integer.toString(r.concurrency())));
    }

    private List<SummaryFieldMapping> summaryFieldMappings() {
        return List.of(
                new SummaryFieldMapping("run_id", s -> s.runId(), false),
                new SummaryFieldMapping("scenario_id", s -> s.scenarioId(), false),
                new SummaryFieldMapping("total_requests", s -> Integer.toString(s.totalRequests()), true),
                new SummaryFieldMapping("successful_requests", s -> Integer.toString(s.successfulRequests()), true),
                new SummaryFieldMapping("failed_requests", s -> Integer.toString(s.failedRequests()), true),
                new SummaryFieldMapping("success_rate", s -> Double.toString(s.successRate()), true),
                new SummaryFieldMapping("minimum_latency_ms", s -> Long.toString(s.minimumLatencyMs()), true),
                new SummaryFieldMapping("maximum_latency_ms", s -> Long.toString(s.maximumLatencyMs()), true),
                new SummaryFieldMapping("mean_latency_ms", s -> Double.toString(s.meanLatencyMs()), true),
                new SummaryFieldMapping("median_latency_ms", s -> Double.toString(s.medianLatencyMs()), true),
                new SummaryFieldMapping("p95_latency_ms", s -> Double.toString(s.p95LatencyMs()), true),
                new SummaryFieldMapping("p99_latency_ms", s -> Double.toString(s.p99LatencyMs()), true),
                new SummaryFieldMapping("distinct_payment_ids", s -> Integer.toString(s.distinctPaymentIds()), true),
                new SummaryFieldMapping("duplicate_responses", s -> Integer.toString(s.duplicateResponses()), true),
                new SummaryFieldMapping("conflicts", s -> Integer.toString(s.conflicts()), true),
                new SummaryFieldMapping("observed_fraud_calls", s -> numberToString(s.observedFraudCalls()), true),
                new SummaryFieldMapping("retry_amplification_factor", s -> numberToString(s.retryAmplificationFactor()), true),
                new SummaryFieldMapping("ledger_entries", s -> numberToString(s.ledgerEntries()), true),
                new SummaryFieldMapping("duplicate_ledger_effects", s -> numberToString(s.duplicateLedgerEffects()), true),
                new SummaryFieldMapping("prevented_duplicates", s -> numberToString(s.preventedDuplicates()), true),
                new SummaryFieldMapping("scenario_status", s -> s.scenarioStatus().name(), false),
                new SummaryFieldMapping("skip_reason", s -> s.skipReason(), false));
    }

    private String runId(JsonNode metadata, List<RequestObservation> requests, List<ScenarioSummary> summaries) {
        if (metadata != null && metadata.hasNonNull("runId")) {
            return metadata.path("runId").asText();
        }
        if (!requests.isEmpty()) {
            return requests.getFirst().runId();
        }
        if (!summaries.isEmpty()) {
            return summaries.getFirst().runId();
        }
        return "";
    }

    private int observedIterationCount(List<RequestObservation> requests) {
        return requests.stream().map(RequestObservation::iteration).collect(Collectors.toSet()).size();
    }

    private String expectedTopLevelType(String file) {
        return switch (file) {
            case "run-metadata.json", "environment.json" -> "object";
            default -> "array";
        };
    }

    private String topLevelType(JsonNode node) {
        if (node == null) {
            return "missing";
        }
        if (node.isObject()) {
            return "object";
        }
        if (node.isArray()) {
            return "array";
        }
        return node.getNodeType().name().toLowerCase(Locale.ROOT);
    }

    private void updateFileInventory(ValidationState state, String file, String classification, String topLevelType, String notes) {
        List<FileInventoryRow> updated = new ArrayList<>();
        boolean replaced = false;
        for (FileInventoryRow row : state.fileInventories) {
            if (row.file().equals(file)) {
                updated.add(new FileInventoryRow(file, row.role(), row.sizeBytes(), classification, topLevelType, notes));
                replaced = true;
            } else {
                updated.add(row);
            }
        }
        if (!replaced) {
            updated.add(new FileInventoryRow(file, "REQUIRED", 0, classification, topLevelType, notes));
        }
        state.fileInventories.clear();
        state.fileInventories.addAll(updated);
    }

    private CsvParseResult parseCsv(String text) {
        List<List<String>> records = new ArrayList<>();
        List<String> record = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        List<String> errors = new ArrayList<>();
        boolean inQuotes = false;
        boolean fieldStarted = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    field.append(ch);
                }
                continue;
            }
            if (ch == '"') {
                if (fieldStarted && field.length() > 0) {
                    errors.add("Unexpected quote inside unquoted field near character " + i);
                }
                inQuotes = true;
                fieldStarted = true;
            } else if (ch == ',') {
                record.add(field.toString());
                field.setLength(0);
                fieldStarted = false;
            } else if (ch == '\r' || ch == '\n') {
                record.add(field.toString());
                field.setLength(0);
                fieldStarted = false;
                if (!(record.size() == 1 && record.getFirst().isEmpty() && i == text.length() - 1)) {
                    records.add(record);
                }
                record = new ArrayList<>();
                if (ch == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
            } else {
                field.append(ch);
                fieldStarted = true;
            }
        }
        if (inQuotes) {
            errors.add("Unclosed quoted field at end of file");
        }
        if (field.length() > 0 || fieldStarted || !record.isEmpty()) {
            record.add(field.toString());
            records.add(record);
        }
        return new CsvParseResult(records, errors);
    }

    private String readUtf8Strict(Path path) throws IOException {
        byte[] bytes = Files.readAllBytes(path);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException ex) {
            throw ex;
        }
    }

    private String sha256(Path path) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (DigestInputStream input = new DigestInputStream(new BufferedInputStream(Files.newInputStream(path)), digest)) {
                byte[] buffer = new byte[8192];
                while (input.read(buffer) != -1) {
                    // DigestInputStream updates the digest as bytes are read.
                }
            }
            StringBuilder out = new StringBuilder();
            for (byte b : digest.digest()) {
                out.append(String.format("%02x", b));
            }
            return out.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private void writeCsv(Path path, List<String> headers, List<? extends List<?>> rows) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            writer.write(String.join(",", headers));
            writer.newLine();
            for (List<?> row : rows) {
                for (int i = 0; i < row.size(); i++) {
                    if (i > 0) {
                        writer.write(',');
                    }
                    writer.write(escapeCsv(row.get(i)));
                }
                writer.newLine();
            }
        }
    }

    private String escapeCsv(Object value) {
        String text = value == null ? "" : value.toString();
        boolean quote = text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r");
        String escaped = text.replace("\"", "\"\"");
        return quote ? "\"" + escaped + "\"" : escaped;
    }

    private boolean isLong(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        try {
            Long.parseLong(value);
            return true;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private boolean isInstant(String value) {
        return parseInstant(value) != null;
    }

    private Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private boolean valuesEqual(String left, String right, boolean numeric) {
        if (!numeric) {
            return Objects.equals(left, right);
        }
        if (left.isBlank() || right.isBlank()) {
            return Objects.equals(left, right);
        }
        try {
            return Math.abs(Double.parseDouble(left) - Double.parseDouble(right)) <= 0.000001D;
        } catch (NumberFormatException ex) {
            return Objects.equals(left, right);
        }
    }

    private boolean isPlaceholder(String value) {
        return value != null && PLACEHOLDERS.contains(value.trim().toUpperCase(Locale.ROOT));
    }

    private String normalizeBlank(Object value) {
        if (value == null) {
            return "";
        }
        return value.toString();
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private String numberToString(Number value) {
        return value == null ? "" : value.toString();
    }

    private String doubleToString(double value) {
        return BigDecimal.valueOf(value).setScale(12, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private String textOr(String current, JsonNode candidate) {
        if (current != null && !current.isBlank()) {
            return current;
        }
        return candidate == null || candidate.isMissingNode() || candidate.isNull() ? "" : candidate.asText();
    }

    private String normalizedPath(String path) {
        return path.replaceAll("\\[\\d+]", "[]");
    }

    private String relative(Path root, Path path) {
        return root.relativize(path).toString().replace('\\', '/');
    }

    public record ValidationSummary(
            String datasetPath,
            String configPath,
            String runId,
            String checksumResult,
            int requestCount,
            int scenarioCount,
            int configuredScenarioCount,
            int iterationCoverage,
            int textualNanCount,
            Map<String, Long> textualNanByFile,
            int nullValueCount,
            int missingFieldCount,
            int criticalIssueCount,
            int warningCount,
            int informationalFindingCount,
            String rawChecksumVerification,
            String jsonValidation,
            String csvValidation,
            String identifierIntegrity,
            String temporalIntegrity,
            String crossFileConsistency,
            String summaryRecalculation,
            String protocolCompliance,
            String missingDataInventory,
            String recommendation,
            boolean rawChecksumFailure) {
    }

    private static final class ValidationState {
        private final Path dataset;
        private final Path config;
        private final Path output;
        private final Map<String, ScenarioDefinition> scenarios;
        private final List<FileInventoryRow> fileInventories = new ArrayList<>();
        private final List<ChecksumRow> checksumRows = new ArrayList<>();
        private final List<Finding> schemaFindings = new ArrayList<>();
        private final List<Finding> consistencyFindings = new ArrayList<>();
        private final List<Finding> identifierFindings = new ArrayList<>();
        private final List<Finding> temporalFindings = new ArrayList<>();
        private final List<Finding> missingDataFindings = new ArrayList<>();
        private final List<NanInventoryRow> nanRows = new ArrayList<>();
        private final Map<MissingDataKey, Integer> missingDataRows = new LinkedHashMap<>();
        private final List<ScenarioCoverageRow> scenarioCoverageRows = new ArrayList<>();
        private final List<SummaryRecalculationRow> summaryRecalculationRows = new ArrayList<>();
        private boolean rawChecksumFailure;
        private int requestCsvCount;
        private int requestJsonCount;
        private int summaryCsvCount;
        private int summaryJsonCount;
        private ProtocolStatusCounts protocolStatusCounts;

        ValidationState(Path dataset, Path config, Path output, Map<String, ScenarioDefinition> scenarios) {
            this.dataset = dataset;
            this.config = config;
            this.output = output;
            this.scenarios = scenarios;
        }
    }

    private record FileInventoryRow(String file, String role, long sizeBytes, String classification, String topLevelType, String notes) {
    }

    private record ChecksumRow(String file, String expectedSha256, String actualSha256, String result) {
    }

    private record ParsedCsv(String artifact, List<String> headers, List<Map<String, String>> rows, List<String> errors) {
    }

    private record CsvParseResult(List<List<String>> records, List<String> errors) {
    }

    private record FieldMapping(String csvName, Function<RequestObservation, String> extractor) {
    }

    private record SummaryFieldMapping(String csvName, Function<ScenarioSummary, String> extractor, boolean numeric) {
    }

    private record JsonContext(String scenarioId, String phase, String metricGroup, String metricName) {
    }

    private record MissingDataKey(String file, String path, String type, String context) {
    }

    private record NanInventoryRow(String file, String jsonPath, String metricName, String scenarioId, String snapshotPhase, String metricGroup) {
    }

    private record ScenarioCoverageRow(
            String scenarioId,
            String family,
            String comparisonGroup,
            int configuredIterations,
            int configuredRequestCount,
            int configuredConcurrency,
            boolean dockerOnly,
            boolean requiresExternalRestart,
            String summaryStatus,
            int requestRows,
            String skipReason,
            String observedIterations) {
    }

    private record SummaryRecalculationRow(String scenario, String field, String recordedValue, String recomputedValue, String absoluteDifference, String severity) {
    }

    private record ProtocolStatusCounts(int passed, int failed, int skipped, int missing) {
    }

    private record Finding(String severity, String artifact, String scope, String field, String message, String expected, String actual) {

        static Finding critical(String artifact, String scope, String field, String message, String expected, String actual) {
            return new Finding("CRITICAL", artifact, scope, field, message, expected, actual);
        }

        static Finding warning(String artifact, String scope, String field, String message, String expected, String actual) {
            return new Finding("WARNING", artifact, scope, field, message, expected, actual);
        }

        static Finding info(String artifact, String scope, String field, String message, String expected, String actual) {
            return new Finding("INFO", artifact, scope, field, message, expected, actual);
        }

        boolean isCritical() {
            return "CRITICAL".equals(severity);
        }

        boolean isWarning() {
            return "WARNING".equals(severity);
        }

        boolean isInfo() {
            return "INFO".equals(severity);
        }

        String toReportLine() {
            return severity + " " + artifact + " " + scope + " " + field + ": " + message
                    + " (expected=" + expected + "; actual=" + actual + ")";
        }
    }

    private static final class TreeSetCompat extends java.util.TreeSet<Integer> {
    }
}
