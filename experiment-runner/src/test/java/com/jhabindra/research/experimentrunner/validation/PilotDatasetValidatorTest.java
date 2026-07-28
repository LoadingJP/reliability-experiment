package com.jhabindra.research.experimentrunner.validation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PilotDatasetValidatorTest {

    @TempDir
    Path tempDir;

    @Test
    void validatesSyntheticDatasetAndWritesArtifacts() throws Exception {
        Fixture fixture = writeFixture(false);
        Path output = tempDir.resolve("validation-output");

        PilotDatasetValidator.ValidationSummary summary =
                new PilotDatasetValidator().validate(fixture.dataset(), fixture.config(), output);

        assertEquals("run-fixture", summary.runId());
        assertEquals(2, summary.requestCount());
        assertEquals(1, summary.scenarioCount());
        assertEquals(0, summary.criticalIssueCount());
        assertTrue(Files.exists(output.resolve("DATASET_VALIDATION_REPORT.md")));
        assertTrue(Files.exists(output.resolve("summary-recalculation.csv")));
        assertTrue(Files.exists(output.resolve("raw-file-checksums.sha256")));
    }

    @Test
    void rejectsContradictoryRequestCsvAndJson() throws Exception {
        Fixture fixture = writeFixture(true);
        Path output = tempDir.resolve("validation-output-mismatch");

        PilotDatasetValidator.ValidationSummary summary =
                new PilotDatasetValidator().validate(fixture.dataset(), fixture.config(), output);

        assertTrue(summary.criticalIssueCount() > 0);
        assertEquals("REJECT_AND_RERUN", summary.recommendation());
        String findings = Files.readString(output.resolve("consistency-findings.csv"), StandardCharsets.UTF_8);
        assertTrue(findings.contains("Field-level request mismatch"));
    }

    private Fixture writeFixture(boolean mismatch) throws Exception {
        Path config = tempDir.resolve(mismatch ? "pilot-mismatch.yml" : "pilot.yml");
        Path dataset = tempDir.resolve(mismatch ? "dataset-mismatch" : "dataset");
        Files.createDirectories(dataset);
        Files.writeString(config, configYaml(), StandardCharsets.UTF_8);

        Files.writeString(dataset.resolve("run-metadata.json"), runMetadataJson(), StandardCharsets.UTF_8);
        Files.writeString(dataset.resolve("environment.json"), environmentJson(), StandardCharsets.UTF_8);
        Files.writeString(dataset.resolve("requests.csv"), requestsCsv(mismatch), StandardCharsets.UTF_8);
        Files.writeString(dataset.resolve("requests.json"), requestsJson(), StandardCharsets.UTF_8);
        Files.writeString(dataset.resolve("metrics-before.json"), metricsJson(5, 10, "before"), StandardCharsets.UTF_8);
        Files.writeString(dataset.resolve("metrics-after.json"), metricsJson(7, 12, "after"), StandardCharsets.UTF_8);
        Files.writeString(dataset.resolve("scenario-summary.csv"), summaryCsv(), StandardCharsets.UTF_8);
        Files.writeString(dataset.resolve("scenario-summary.json"), summaryJson(), StandardCharsets.UTF_8);
        Files.writeString(dataset.resolve("failures.json"), "[]", StandardCharsets.UTF_8);
        return new Fixture(config, dataset);
    }

    private String configYaml() {
        return String.join("\n",
                "services:",
                "  fraud:",
                "    baseUrl: \"http://localhost:8081\"",
                "  payment:",
                "    baseUrl: \"http://localhost:8080\"",
                "  eventConsumer:",
                "    baseUrl: \"http://localhost:8082\"",
                "runner:",
                "  outputDirectory: \"results\"",
                "  requestCount: 2",
                "  concurrency: 1",
                "  iterations: 1",
                "  warmupCount: 0",
                "  healthTimeoutMillis: 30000",
                "  healthPollMillis: 500",
                "  requestTimeoutMillis: 10000",
                "  delayBetweenScenariosMillis: 0",
                "  dockerScenariosEnabled: true",
                "payload:",
                "  accountId: \"acct\"",
                "  merchantId: \"merchant\"",
                "  amount: 42.00",
                "  changedAmount: 43.00",
                "  currency: \"USD\"",
                "scenarios:",
                "  - scenarioId: \"baseline-fixture\"",
                "    family: \"BASELINE\"",
                "    comparisonGroup: \"healthy-baseline\"",
                "    fraudMode: \"NORMAL\"",
                "    resilienceMode: \"BASELINE\"",
                "    idempotencyMode: \"NONE\"",
                "    consumerMode: \"IDEMPOTENT\"",
                "    consumerFaultMode: \"NORMAL\"",
                "    requestCount: 2",
                "    concurrency: 1",
                "    iterations: 1",
                "    warmupCount: 0",
                "    idempotencyKeyStrategy: \"NONE\"",
                "    requiresEventConsumer: true");
    }

    private String runMetadataJson() {
        return """
                {
                  "runId": "run-fixture",
                  "startedAt": "2026-01-01T00:00:00Z",
                  "completedAt": "2026-01-01T00:00:01Z",
                  "startingCommit": "abcdef",
                  "branch": "test",
                  "configuration": {
                    "scenarios": [ {
                      "scenarioId": "baseline-fixture",
                      "family": "BASELINE",
                      "comparisonGroup": "healthy-baseline",
                      "fraudMode": "NORMAL",
                      "resilienceMode": "BASELINE",
                      "idempotencyMode": "NONE",
                      "consumerMode": "IDEMPOTENT",
                      "consumerFaultMode": "NORMAL",
                      "requestCount": 2,
                      "concurrency": 1,
                      "iterations": 1,
                      "dockerOnly": false
                    } ]
                  },
                  "serviceInfo": { }
                }
                """;
    }

    private String environmentJson() {
        return """
                {
                  "capturedAt": "2026-01-01T00:00:00Z",
                  "javaVersion": "21",
                  "javaVendor": "test",
                  "osName": "test",
                  "osVersion": "1",
                  "osArch": "x64",
                  "userDir": "fixture",
                  "environment": { }
                }
                """;
    }

    private String requestsCsv(boolean mismatch) {
        String latency = mismatch ? "99" : "10";
        return String.join("\n",
                "run_id,scenario_id,iteration,request_index,request_id,idempotency_key,event_id,start_time,end_time,latency_ms,http_status,success,payment_id,duplicate,error_type,error_message,fraud_mode,resilience_mode,idempotency_mode,consumer_mode,consumer_fault_mode,concurrency",
                "run-fixture,baseline-fixture,1,0,run-fixture-baseline-fixture-i1-r0,,evt-pay-1,2026-01-01T00:00:00Z,2026-01-01T00:00:00.010Z," + latency + ",200,true,pay-1,false,,,NORMAL,BASELINE,NONE,IDEMPOTENT,NORMAL,1",
                "run-fixture,baseline-fixture,1,1,run-fixture-baseline-fixture-i1-r1,,evt-pay-2,2026-01-01T00:00:00.020Z,2026-01-01T00:00:00.040Z,20,200,true,pay-2,false,,,NORMAL,BASELINE,NONE,IDEMPOTENT,NORMAL,1",
                "");
    }

    private String requestsJson() {
        return """
                [ {
                  "runId": "run-fixture",
                  "scenarioId": "baseline-fixture",
                  "iteration": 1,
                  "requestIndex": 0,
                  "requestId": "run-fixture-baseline-fixture-i1-r0",
                  "idempotencyKey": null,
                  "eventId": "evt-pay-1",
                  "startTime": "2026-01-01T00:00:00Z",
                  "endTime": "2026-01-01T00:00:00.010Z",
                  "latencyMs": 10,
                  "httpStatus": 200,
                  "success": true,
                  "paymentId": "pay-1",
                  "duplicate": false,
                  "errorType": null,
                  "errorMessage": null,
                  "fraudMode": "NORMAL",
                  "resilienceMode": "BASELINE",
                  "idempotencyMode": "NONE",
                  "consumerMode": "IDEMPOTENT",
                  "consumerFaultMode": "NORMAL",
                  "concurrency": 1,
                  "fraudServiceCallCount": 1,
                  "retryCount": 0,
                  "paymentStatus": "APPROVED",
                  "finalOutcome": "PAYMENT_APPROVED",
                  "conflictReason": null,
                  "rawResponse": { }
                }, {
                  "runId": "run-fixture",
                  "scenarioId": "baseline-fixture",
                  "iteration": 1,
                  "requestIndex": 1,
                  "requestId": "run-fixture-baseline-fixture-i1-r1",
                  "idempotencyKey": null,
                  "eventId": "evt-pay-2",
                  "startTime": "2026-01-01T00:00:00.020Z",
                  "endTime": "2026-01-01T00:00:00.040Z",
                  "latencyMs": 20,
                  "httpStatus": 200,
                  "success": true,
                  "paymentId": "pay-2",
                  "duplicate": false,
                  "errorType": null,
                  "errorMessage": null,
                  "fraudMode": "NORMAL",
                  "resilienceMode": "BASELINE",
                  "idempotencyMode": "NONE",
                  "consumerMode": "IDEMPOTENT",
                  "consumerFaultMode": "NORMAL",
                  "concurrency": 1,
                  "fraudServiceCallCount": 1,
                  "retryCount": 0,
                  "paymentStatus": "APPROVED",
                  "finalOutcome": "PAYMENT_APPROVED",
                  "conflictReason": null,
                  "rawResponse": { }
                } ]
                """;
    }

    private String metricsJson(int fraudCount, int ledgerCount, String phase) {
        return """
                [ {
                  "runId": "run-fixture",
                  "scenarioId": "baseline-fixture",
                  "phase": "%s",
                  "capturedAt": "2026-01-01T00:00:00.500Z",
                  "fraudMetrics": {
                    "fraud.requests.received": { "measurements": [ { "statistic": "COUNT", "value": %d } ] }
                  },
                  "paymentMetrics": {
                    "payment.idempotency.prevented.duplicate.executions.total": { "measurements": [ { "statistic": "COUNT", "value": 0 } ] }
                  },
                  "eventConsumerMetrics": {
                    "event.consumer.ledger.effects.created.total": { "measurements": [ { "statistic": "COUNT", "value": %d } ] },
                    "event.consumer.ledger.effects.duplicate.total": { "measurements": [ { "statistic": "COUNT", "value": 0 } ] },
                    "event.consumer.ledger.effects.prevented.total": { "measurements": [ { "statistic": "COUNT", "value": 0 } ] }
                  },
                  "fraudStatus": { },
                  "paymentStatus": { },
                  "eventConsumerStatus": { }
                } ]
                """.formatted(phase, fraudCount, ledgerCount);
    }

    private String summaryCsv() {
        return String.join("\n",
                "run_id,scenario_id,total_requests,successful_requests,failed_requests,success_rate,minimum_latency_ms,maximum_latency_ms,mean_latency_ms,median_latency_ms,p95_latency_ms,p99_latency_ms,distinct_payment_ids,duplicate_responses,conflicts,observed_fraud_calls,retry_amplification_factor,ledger_entries,duplicate_ledger_effects,prevented_duplicates,scenario_status,skip_reason",
                "run-fixture,baseline-fixture,2,2,0,1.0,10,20,15.0,15.0,19.5,19.9,2,0,0,2,1.0,2,0,0,PASSED,",
                "");
    }

    private String summaryJson() {
        return """
                [ {
                  "runId": "run-fixture",
                  "scenarioId": "baseline-fixture",
                  "totalRequests": 2,
                  "successfulRequests": 2,
                  "failedRequests": 0,
                  "successRate": 1.0,
                  "minimumLatencyMs": 10,
                  "maximumLatencyMs": 20,
                  "meanLatencyMs": 15.0,
                  "medianLatencyMs": 15.0,
                  "p95LatencyMs": 19.5,
                  "p99LatencyMs": 19.9,
                  "distinctPaymentIds": 2,
                  "duplicateResponses": 0,
                  "conflicts": 0,
                  "observedFraudCalls": 2,
                  "retryAmplificationFactor": 1.0,
                  "ledgerEntries": 2,
                  "duplicateLedgerEffects": 0,
                  "preventedDuplicates": 0,
                  "scenarioStatus": "PASSED",
                  "skipReason": null
                } ]
                """;
    }

    private record Fixture(Path config, Path dataset) {
    }
}
