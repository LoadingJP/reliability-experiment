package com.jhabindra.research.analysis;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

final class TestDatasets {
    private TestDatasets() {
    }

    static void writeMinimalDataset(Path root) throws IOException {
        Files.createDirectories(root);
        Files.writeString(root.resolve("requests.csv"), """
                run_id,scenario_id,iteration,request_index,request_id,idempotency_key,event_id,start_time,end_time,latency_ms,http_status,success,payment_id,duplicate,error_type,error_message,fraud_mode,resilience_mode,idempotency_mode,consumer_mode,consumer_fault_mode,concurrency
                test-run,baseline,1,0,req-1,key-1,evt-1,2026-07-28T00:00:00Z,2026-07-28T00:00:00.100Z,100,200,true,pay-1,false,,,NORMAL,BASELINE,ATOMIC,IDEMPOTENT,NORMAL,1
                test-run,baseline,1,1,req-2,key-2,evt-2,2026-07-28T00:00:01Z,2026-07-28T00:00:01.200Z,200,200,true,pay-2,false,,,NORMAL,BASELINE,ATOMIC,IDEMPOTENT,NORMAL,1
                """, StandardCharsets.UTF_8);

        Files.writeString(root.resolve("requests.json"), """
                [ {
                  "runId" : "test-run",
                  "scenarioId" : "baseline",
                  "iteration" : 1,
                  "requestIndex" : 0,
                  "requestId" : "req-1",
                  "idempotencyKey" : "key-1",
                  "eventId" : "evt-1",
                  "startTime" : "2026-07-28T00:00:00Z",
                  "endTime" : "2026-07-28T00:00:00.100Z",
                  "latencyMs" : 100,
                  "httpStatus" : 200,
                  "success" : true,
                  "paymentId" : "pay-1",
                  "duplicate" : false,
                  "errorType" : null,
                  "errorMessage" : null,
                  "fraudMode" : "NORMAL",
                  "resilienceMode" : "BASELINE",
                  "idempotencyMode" : "ATOMIC",
                  "consumerMode" : "IDEMPOTENT",
                  "consumerFaultMode" : "NORMAL",
                  "concurrency" : 1,
                  "fraudServiceCallCount" : 1,
                  "retryCount" : 0,
                  "paymentStatus" : "APPROVED",
                  "finalOutcome" : "PAYMENT_APPROVED",
                  "conflictReason" : null,
                  "rawResponse" : { "paymentId" : "pay-1" }
                }, {
                  "runId" : "test-run",
                  "scenarioId" : "baseline",
                  "iteration" : 1,
                  "requestIndex" : 1,
                  "requestId" : "req-2",
                  "idempotencyKey" : "key-2",
                  "eventId" : "evt-2",
                  "startTime" : "2026-07-28T00:00:01Z",
                  "endTime" : "2026-07-28T00:00:01.200Z",
                  "latencyMs" : 200,
                  "httpStatus" : 200,
                  "success" : true,
                  "paymentId" : "pay-2",
                  "duplicate" : false,
                  "errorType" : null,
                  "errorMessage" : null,
                  "fraudMode" : "NORMAL",
                  "resilienceMode" : "BASELINE",
                  "idempotencyMode" : "ATOMIC",
                  "consumerMode" : "IDEMPOTENT",
                  "consumerFaultMode" : "NORMAL",
                  "concurrency" : 1,
                  "fraudServiceCallCount" : 1,
                  "retryCount" : 0,
                  "paymentStatus" : "APPROVED",
                  "finalOutcome" : "PAYMENT_APPROVED",
                  "conflictReason" : null,
                  "rawResponse" : { "paymentId" : "pay-2" }
                } ]
                """, StandardCharsets.UTF_8);

        Files.writeString(root.resolve("scenario-summary.csv"), """
                run_id,scenario_id,total_requests,successful_requests,failed_requests,success_rate,minimum_latency_ms,maximum_latency_ms,mean_latency_ms,median_latency_ms,p95_latency_ms,p99_latency_ms,distinct_payment_ids,duplicate_responses,conflicts,observed_fraud_calls,retry_amplification_factor,ledger_entries,duplicate_ledger_effects,prevented_duplicates,scenario_status,skip_reason
                test-run,baseline,2,2,0,1.0,100,200,150.0,150.0,195.0,199.0,2,0,0,2,1.0,2,0,0,PASSED,
                """, StandardCharsets.UTF_8);

        Files.writeString(root.resolve("scenario-summary.json"), """
                [ {
                  "runId" : "test-run",
                  "scenarioId" : "baseline",
                  "totalRequests" : 2,
                  "successfulRequests" : 2,
                  "failedRequests" : 0,
                  "successRate" : 1.0,
                  "minimumLatencyMs" : 100,
                  "maximumLatencyMs" : 200,
                  "meanLatencyMs" : 150.0,
                  "medianLatencyMs" : 150.0,
                  "p95LatencyMs" : 195.0,
                  "p99LatencyMs" : 199.0,
                  "distinctPaymentIds" : 2,
                  "duplicateResponses" : 0,
                  "conflicts" : 0,
                  "observedFraudCalls" : 2,
                  "retryAmplificationFactor" : 1.0,
                  "ledgerEntries" : 2,
                  "duplicateLedgerEffects" : 0,
                  "preventedDuplicates" : 0,
                  "scenarioStatus" : "PASSED",
                  "skipReason" : null
                } ]
                """, StandardCharsets.UTF_8);

        Files.writeString(root.resolve("failures.json"), "[]\n", StandardCharsets.UTF_8);
        Files.writeString(root.resolve("metrics-before.json"), metricSnapshot("before"), StandardCharsets.UTF_8);
        Files.writeString(root.resolve("metrics-after.json"), metricSnapshot("after"), StandardCharsets.UTF_8);
        Files.writeString(root.resolve("environment.json"), """
                {
                  "capturedAt" : "2026-07-28T00:00:00Z",
                  "javaVersion" : "21",
                  "javaVendor" : "test",
                  "osName" : "test",
                  "osVersion" : "test",
                  "osArch" : "x86_64",
                  "environment" : { }
                }
                """, StandardCharsets.UTF_8);
        Files.writeString(root.resolve("run-metadata.json"), """
                {
                  "runId" : "test-run",
                  "startedAt" : "2026-07-28T00:00:00Z",
                  "completedAt" : "2026-07-28T00:00:02Z",
                  "startingCommit" : "abcdef",
                  "branch" : "test",
                  "configuration" : {
                    "scenarios" : [ {
                      "scenarioId" : "baseline",
                      "family" : "baseline",
                      "comparisonGroup" : "baseline",
                      "fraudMode" : "NORMAL",
                      "resilienceMode" : "BASELINE",
                      "idempotencyMode" : "ATOMIC",
                      "consumerMode" : "IDEMPOTENT",
                      "consumerFaultMode" : "NORMAL",
                      "idempotencyKeyStrategy" : "UNIQUE_PER_REQUEST",
                      "changedPayloadDuplicate" : false,
                      "dockerOnly" : false,
                      "requiresEventConsumer" : true,
                      "requiresExternalRestart" : false
                    } ]
                  },
                  "serviceInfo" : { }
                }
                """, StandardCharsets.UTF_8);
    }

    private static String metricSnapshot(String phase) {
        return """
                [ {
                  "runId" : "test-run",
                  "scenarioId" : "baseline",
                  "phase" : "%s",
                  "capturedAt" : "2026-07-28T00:00:00Z",
                  "fraudMetrics" : { },
                  "paymentMetrics" : { },
                  "eventConsumerMetrics" : { },
                  "fraudStatus" : { },
                  "paymentStatus" : { },
                  "eventConsumerStatus" : { }
                } ]
                """.formatted(phase);
    }
}
