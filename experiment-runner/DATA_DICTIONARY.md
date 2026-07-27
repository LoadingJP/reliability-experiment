# Experiment Runner Data Dictionary

This dictionary documents the V1 Experiment Runner output files. Raw JSON and
CSV files are authoritative. Summary files are derived from raw request rows,
status snapshots, and metric deltas.

Null is not zero. Missing metrics must remain missing. Skipped scenarios must
retain a reason. No measured value may be manually replaced.

## `requests.csv`

| Field | Meaning | Unit | Source | Null behavior | Raw or derived |
|---|---|---|---|---|---|
| `run_id` | Effective runner run ID. | Identifier | Runner configuration or generated run ID | Not null for written rows | Raw |
| `scenario_id` | Stable scenario ID from YAML. | Identifier | Scenario configuration | Not null for written rows | Raw |
| `iteration` | Measured iteration number; warm-up uses iteration 0 internally and is not written. | Count | Workload executor | Not null | Raw |
| `request_index` | Zero-based request index within the iteration. | Count | Workload executor | Not null | Raw |
| `request_id` | Unique payment request ID generated from run, scenario, iteration, and request index. | Identifier | `ExperimentIds.requestId` | Not null | Raw |
| `idempotency_key` | Idempotency key sent as `Idempotency-Key`, when configured. | Identifier | `ExperimentIds.idempotencyKey` | Blank means no key was sent | Raw |
| `event_id` | Expected event ID, `evt-` plus `payment_id`, when a payment ID exists. | Identifier | Runner derived from response payment ID | Blank when no payment ID exists | Derived |
| `start_time` | Client-side request start time. | ISO-8601 timestamp | Workload executor | Not null | Raw |
| `end_time` | Client-side request end time. | ISO-8601 timestamp | Workload executor | Not null | Raw |
| `latency_ms` | Client-observed elapsed time for the payment request. | Milliseconds | Workload executor clock | Not null | Raw |
| `http_status` | HTTP status returned by Payment Service; `0` indicates no HTTP response was received. | HTTP status code | Payment client | Not null | Raw |
| `success` | Runner success classification for the payment response. | Boolean | Workload executor | Not null | Derived |
| `payment_id` | Payment ID returned by Payment Service. | Identifier | Payment response body | Blank when unavailable | Raw |
| `duplicate` | Payment response duplicate flag. | Boolean | Payment response body | `false` when no typed response exists | Raw |
| `error_type` | Error category or HTTP/client failure type. | String code | Payment response body or client exception | Blank when no error is classified | Derived |
| `error_message` | Conflict reason or client error message. | Text | Payment response body or client exception | Blank when unavailable | Raw |
| `fraud_mode` | Fraud mode configured for the scenario. | Enum value | Scenario configuration | Not null | Raw |
| `resilience_mode` | Payment resilience mode configured for the scenario. | Enum value | Scenario configuration | Not null | Raw |
| `idempotency_mode` | Payment idempotency mode configured for the scenario. | Enum value | Scenario configuration | Not null | Raw |
| `consumer_mode` | Event Consumer mode configured for the scenario. | Enum value | Scenario configuration | Not null | Raw |
| `consumer_fault_mode` | Event Consumer fault mode configured for the scenario. | Enum value | Scenario configuration | Not null | Raw |
| `concurrency` | Scenario concurrency configured for the measured request batch. | Concurrent requests | Scenario configuration after defaults | Not null | Raw |

`requests.json` contains the same observation record plus additional raw
response fields preserved by the Java model: `fraudServiceCallCount`,
`retryCount`, `paymentStatus`, `finalOutcome`, `conflictReason`, and
`rawResponse`.

## `scenario-summary.csv`

| Field | Meaning | Unit | Source | Null behavior | Raw or derived |
|---|---|---|---|---|---|
| `run_id` | Effective runner run ID. | Identifier | Runner configuration or generated run ID | Not null | Raw |
| `scenario_id` | Stable scenario ID from YAML. | Identifier | Scenario configuration | Not null | Raw |
| `total_requests` | Count of measured request observations. | Count | `requests.*` | Zero for skipped scenarios | Derived |
| `successful_requests` | Count of observations classified as successful. | Count | `requests.*` | Zero when none | Derived |
| `failed_requests` | `total_requests - successful_requests`. | Count | Scenario summarizer | Zero when none | Derived |
| `success_rate` | `successful_requests / total_requests`; `0` when total is zero. | Ratio | Scenario summarizer | Not null | Derived |
| `minimum_latency_ms` | Minimum measured latency. | Milliseconds | Request observations | Zero when no observations | Derived |
| `maximum_latency_ms` | Maximum measured latency. | Milliseconds | Request observations | Zero when no observations | Derived |
| `mean_latency_ms` | Arithmetic mean of measured request latency. | Milliseconds | Request observations | Zero when no observations | Derived |
| `median_latency_ms` | Median measured request latency. | Milliseconds | Request observations | Zero when no observations | Derived |
| `p95_latency_ms` | Linear-interpolated 95th percentile request latency. | Milliseconds | Request observations | Zero when no observations | Derived |
| `p99_latency_ms` | Linear-interpolated 99th percentile request latency. | Milliseconds | Request observations | Zero when no observations | Derived |
| `distinct_payment_ids` | Number of unique nonblank payment IDs in the scenario. | Count | Request observations | Zero when none | Derived |
| `duplicate_responses` | Count of request observations with `duplicate=true`. | Count | Request observations | Zero when none | Derived |
| `conflicts` | Count of HTTP 409 observations or nonblank conflict reasons. | Count | Request observations | Zero when none | Derived |
| `observed_fraud_calls` | Fraud request count delta, falling back to response `fraudServiceCallCount` sums when metric delta is missing. | Count | Metrics before/after or request responses | Blank when unavailable | Derived |
| `retry_amplification_factor` | `observed_fraud_calls / total_requests`. | Ratio | Scenario summarizer | Blank when fraud calls or requests are unavailable | Derived |
| `ledger_entries` | Delta of `event.consumer.ledger.effects.created.total`. | Count | Event Consumer metrics before/after | Blank when metric is unavailable | Derived |
| `duplicate_ledger_effects` | Delta of `event.consumer.ledger.effects.duplicate.total`. | Count | Event Consumer metrics before/after | Blank when metric is unavailable | Derived |
| `prevented_duplicates` | Sum of Payment duplicate-prevention and Event Consumer duplicate-prevention metric deltas. | Count | Payment and Event Consumer metrics before/after | Blank when both metrics are unavailable | Derived |
| `scenario_status` | Scenario execution status. | Enum value | Runner scenario lifecycle | Not null; expected values include `PASSED`, `FAILED`, `SKIPPED` | Raw |
| `skip_reason` | Reason a scenario was skipped. | Text | Runner precondition checks | Blank unless `scenario_status=SKIPPED` | Raw |

## `run-metadata.json`

| Field | Meaning | Unit | Source | Null behavior | Raw or derived |
|---|---|---|---|---|---|
| `runId` | Effective run ID. | Identifier | Runner configuration or generated run ID | Not null | Raw |
| `startedAt` | Run start timestamp. | ISO-8601 timestamp | Runner clock | Not null | Raw |
| `completedAt` | Run completion timestamp. | ISO-8601 timestamp | Runner clock | Null until the final metadata write | Raw |
| `startingCommit` | Git commit reported by `git rev-parse HEAD`. | Git SHA or status text | Runner Git metadata helper | `unavailable` or `interrupted` when Git cannot be read | Raw |
| `branch` | Git branch reported by `git rev-parse --abbrev-ref HEAD`. | Branch name | Runner Git metadata helper | `unavailable` or `interrupted` when Git cannot be read | Raw |
| `configuration` | Effective Experiment Runner configuration after defaults and CLI overrides. | Object | YAML, defaults, and CLI overrides | Not null | Raw |
| `serviceInfo` | Actuator info payloads for Fraud Service, Payment Service, and Event Consumer. | Object | `/actuator/info` calls | Contains `_error` or `available=false` when unavailable | Raw |

Important nested `configuration` fields:

| Field | Meaning | Unit | Source | Null behavior | Raw or derived |
|---|---|---|---|---|---|
| `services.fraud.baseUrl` | Fraud Service base URL. | URL | YAML/defaults | Not null after defaults | Raw |
| `services.payment.baseUrl` | Payment Service base URL. | URL | YAML/defaults | Not null after defaults | Raw |
| `services.eventConsumer.baseUrl` | Event Consumer base URL. | URL | YAML/defaults | Not null after defaults | Raw |
| `runner.outputDirectory` | Root output directory. | Relative or absolute path | YAML/defaults/CLI | Not null after defaults | Raw |
| `runner.requestCount` | Default measured request count per scenario. | Count | YAML/defaults | Positive after defaults | Raw |
| `runner.concurrency` | Default concurrency per scenario. | Concurrent requests | YAML/defaults | Positive after defaults | Raw |
| `runner.iterations` | Default iteration count per scenario. | Count | YAML/defaults | Positive after defaults | Raw |
| `runner.warmupCount` | Default warm-up request count. | Count | YAML/defaults | Zero or positive after defaults | Raw |
| `runner.healthTimeoutMillis` | Health and selected wait timeout. | Milliseconds | YAML/defaults | Not null | Raw |
| `runner.healthPollMillis` | Poll interval for health and selected waits. | Milliseconds | YAML/defaults | Not null | Raw |
| `runner.requestTimeoutMillis` | Runner HTTP request timeout. | Milliseconds | YAML/defaults | Not null | Raw |
| `runner.delayBetweenScenariosMillis` | Delay after each scenario. | Milliseconds | YAML/defaults | Not null | Raw |
| `runner.dockerScenariosEnabled` | Whether Docker-only scenarios may run. | Boolean | YAML/defaults | Not null | Raw |
| `payload.accountId` | Payment account ID. | Identifier | YAML/defaults | Not null in V1 configs | Raw |
| `payload.merchantId` | Payment merchant ID. | Identifier | YAML/defaults | Not null in V1 configs | Raw |
| `payload.amount` | Normal payment amount. | Currency amount | YAML/defaults | Not null in V1 configs | Raw |
| `payload.changedAmount` | Changed amount for changed-payload duplicate scenarios. | Currency amount | YAML/defaults | Not null in V1 configs | Raw |
| `payload.currency` | Payment currency. | ISO-like currency code | YAML/defaults | Not null in V1 configs | Raw |
| `scenarios[].scenarioId` | Stable scenario ID. | Identifier | YAML/defaults | Not null after defaults | Raw |
| `scenarios[].family` | Scenario family. | Enum value | YAML/defaults | Not null after defaults | Raw |
| `scenarios[].comparisonGroup` | Comparison group for protocol analysis. | Identifier | YAML | Required by V1 configs | Raw |
| `scenarios[].fraudMode` | Fraud mode. | Enum value | YAML/defaults | Not null after defaults | Raw |
| `scenarios[].resilienceMode` | Payment resilience mode. | Enum value | YAML/defaults | Not null after defaults | Raw |
| `scenarios[].idempotencyMode` | Payment idempotency mode. | Enum value | YAML/defaults | Not null after defaults | Raw |
| `scenarios[].consumerMode` | Event Consumer mode. | Enum value | YAML/defaults | Not null after defaults | Raw |
| `scenarios[].consumerFaultMode` | Event Consumer fault mode. | Enum value | YAML/defaults | Not null after defaults | Raw |
| `scenarios[].requestCount` | Scenario request count override or defaulted value. | Count | YAML/defaults | Positive after defaults | Raw |
| `scenarios[].concurrency` | Scenario concurrency override or defaulted value. | Concurrent requests | YAML/defaults | Positive after defaults | Raw |
| `scenarios[].iterations` | Scenario iteration override or defaulted value. | Count | YAML/defaults | Positive after defaults | Raw |
| `scenarios[].warmupCount` | Scenario warm-up override or defaulted value. | Count | YAML/defaults | Zero or positive after defaults | Raw |
| `scenarios[].idempotencyKeyStrategy` | Strategy for generating idempotency keys. | Enum value | YAML/defaults | Not null after defaults | Raw |
| `scenarios[].changedPayloadDuplicate` | Whether duplicate-intent requests change payload after the first request. | Boolean | YAML/defaults | Not null | Raw |
| `scenarios[].dockerOnly` | Whether the scenario requires Docker/Kafka availability. | Boolean | YAML/defaults | Not null | Raw |
| `scenarios[].requiresEventConsumer` | Whether Event Consumer health and configuration are required. | Boolean | YAML/defaults | Not null | Raw |
| `scenarios[].requiresExternalRestart` | Whether the scenario requires external restart orchestration. | Boolean | YAML/defaults | Not null | Raw |

## `environment.json`

| Field | Meaning | Unit | Source | Null behavior | Raw or derived |
|---|---|---|---|---|---|
| `capturedAt` | Environment capture timestamp. | ISO-8601 timestamp | Runner clock | Not null | Raw |
| `javaVersion` | Java runtime version. | Version string | JVM system property | Blank/null only if JVM property is unavailable | Raw |
| `javaVendor` | Java runtime vendor. | Text | JVM system property | Blank/null only if JVM property is unavailable | Raw |
| `osName` | Operating system name. | Text | JVM system property | Blank/null only if JVM property is unavailable | Raw |
| `osVersion` | Operating system version. | Version string | JVM system property | Blank/null only if JVM property is unavailable | Raw |
| `osArch` | Operating system architecture. | Text | JVM system property | Blank/null only if JVM property is unavailable | Raw |
| `userDir` | Process working directory. | Path | JVM system property | Blank/null only if JVM property is unavailable | Raw |
| `environment` | Safe JVM property map. | Object | Environment collector | Not null; individual values may be blank | Raw |
| `environment.java.home` | Java home path. | Path | JVM system property | Blank/null only if unavailable | Raw |
| `environment.java.vm.name` | JVM implementation name. | Text | JVM system property | Blank/null only if unavailable | Raw |
| `environment.file.encoding` | Default file encoding. | Encoding name | JVM system property | Blank/null only if unavailable | Raw |
| `environment.user.timezone` | JVM user timezone. | Timezone ID | JVM system property | Blank/null only if unavailable | Raw |

## `metrics-before.json` and `metrics-after.json`

Each file is an array of metric snapshots. `metrics-before.json` captures the
state immediately before each measured scenario batch. `metrics-after.json`
captures the state after the batch, or after a scenario failure.

| Field | Meaning | Unit | Source | Null behavior | Raw or derived |
|---|---|---|---|---|---|
| `runId` | Effective run ID. | Identifier | Runner | Not null | Raw |
| `scenarioId` | Scenario ID for the snapshot. | Identifier | Scenario configuration | Not null | Raw |
| `phase` | Snapshot phase such as `before`, `after`, `after-failure`, or `skipped`. | Text | Runner lifecycle | Not null | Raw |
| `capturedAt` | Snapshot capture timestamp. | ISO-8601 timestamp | Runner clock | Not null | Raw |
| `fraudMetrics` | Map of Fraud Service Actuator metric name to raw metric payload. | Object | `/actuator/metrics` and `/actuator/metrics/{name}` | Empty or contains `_collection_error` when unavailable | Raw |
| `paymentMetrics` | Map of Payment Service Actuator metric name to raw metric payload. | Object | `/actuator/metrics` and `/actuator/metrics/{name}` | Empty or contains `_collection_error` when unavailable | Raw |
| `eventConsumerMetrics` | Map of Event Consumer Actuator metric name to raw metric payload. | Object | `/actuator/metrics` and `/actuator/metrics/{name}` | Empty or contains `_collection_error` when unavailable | Raw |
| `fraudStatus` | Fraud admin mode/config snapshot. | Object | Fraud admin endpoints | Contains `_error` when unavailable | Raw |
| `paymentStatus` | Payment resilience mode, idempotency mode, and row-count status. | Object | Payment admin endpoints | Contains `_error` when unavailable | Raw |
| `eventConsumerStatus` | Event Consumer mode, fault mode, topic, settings, and row-count status. | Object | Event Consumer admin endpoints | Contains `_error` when unavailable | Raw |

Common Actuator metric payload fields include `name`, `description`,
`baseUnit`, `measurements`, and `availableTags`. They are preserved exactly as
returned by Actuator. Missing metric names must not be filled with zeros.

## `failures.json`

| Field | Meaning | Unit | Source | Null behavior | Raw or derived |
|---|---|---|---|---|---|
| `runId` | Effective run ID. | Identifier | Runner | Not null | Raw |
| `scenarioId` | Scenario associated with the failure or skip. | Identifier | Scenario configuration | Not null | Raw |
| `iteration` | Iteration associated with the failure, when applicable. | Count | Runner | Null when not tied to one request iteration | Raw |
| `requestIndex` | Request index associated with the failure, when applicable. | Count | Runner | Null when not tied to one request | Raw |
| `phase` | Failure phase, such as `precondition`, `scenario`, or `interrupted`. | Text | Runner lifecycle | Not null | Raw |
| `errorType` | Error category, exception type, or `SKIPPED`. | Text | Runner exception handling | Not null for written failures | Raw |
| `errorMessage` | Failure message or skip reason. | Text | Runner exception handling | Blank/null only when no message exists | Raw |
| `timestamp` | Failure record timestamp. | ISO-8601 timestamp | Runner clock | Not null | Raw |

## Authority Rules

- Raw files are authoritative.
- `scenario-summary.*` files are derived.
- Null is not zero.
- Missing metrics must remain missing.
- Skipped scenarios must retain `skip_reason`.
- No measured value may be manually replaced.
- Any later cleaned dataset must be stored separately and trace back to the raw
  run directory and commit.
