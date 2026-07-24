# Experiment Runner

`experiment-runner` is a lightweight Java 21 command-line module that
orchestrates reliability scenarios across Fraud Service, Payment Service, and
Event Consumer. It writes raw observations and descriptive summaries only. It
does not generate statistical conclusions, research claims, or paper text.

## Architecture

The runner uses typed HTTP clients for service control and audit collection:

- Fraud Service admin/config and Actuator health/metrics.
- Payment Service admin/config, payment creation, persistence status, and
  Actuator health/metrics.
- Event Consumer admin/config, ledger status, and Actuator health/metrics.

Execution flow:

1. Create a unique `results/<run-id>/` directory.
2. Record environment and configuration metadata.
3. For each scenario, wait for required service health.
4. Configure Fraud, Payment, and Event Consumer modes.
5. Run optional warmup requests.
6. Capture metrics and status before the measured batch.
7. Execute sequential or bounded concurrent payment requests.
8. Capture metrics and status after the batch.
9. Write request rows, metric snapshots, summaries, and failures after each
   scenario so partial data survives later failures.

## Existing API Contracts

Fraud Service, default `http://localhost:8081`:

- `GET /actuator/health`
- `GET /actuator/metrics`
- `GET /actuator/metrics/{metricName}`
- `GET /actuator/info`
- `GET /admin/mode`
- `POST /admin/mode?mode=NORMAL|SLOW|VARIABLE_LATENCY|INTERMITTENT_FAILURE|HTTP_ERROR|TIMEOUT`
- `GET /admin/config`
- `POST /admin/config`
- `POST /fraud/check`

Payment Service, default `http://localhost:8080`:

- `GET /actuator/health`
- `GET /actuator/metrics`
- `GET /actuator/metrics/{metricName}`
- `GET /actuator/info`
- `GET|POST /admin/resilience-mode?mode=BASELINE|NAIVE_RETRY|CONTROLLED|COORDINATED`
- `GET|POST /admin/idempotency-mode?mode=NONE|NON_ATOMIC|ATOMIC`
- `GET|POST /admin/ablation-cell?cell=...`
- `GET /admin/status?runId=...&idempotencyKey=...`
- `POST /payments` with optional `Idempotency-Key` header.

Payment request fields:

`requestId`, `runId`, `accountId`, `merchantId`, `amount`, `currency`,
`idempotencyKey`.

Payment response fields captured by the runner:

`paymentId`, `requestId`, `runId`, `paymentStatus`, `fraudDecision`,
`resilienceMode`, `ablationCell`, `finalOutcome`, `totalLatencyMs`,
`fraudServiceCallCount`, `retryCount`, `errorCategory`, `duplicate`,
`idempotencyMode`, `idempotencyStatus`, `originalPaymentId`,
`conflictReason`.

Event Consumer, default `http://localhost:8082`:

- `GET /actuator/health`
- `GET /actuator/metrics`
- `GET /actuator/metrics/{metricName}`
- `GET /actuator/info`
- `GET|POST /admin/mode?mode=NON_IDEMPOTENT|IDEMPOTENT`
- `GET|POST /admin/fault-mode?mode=NORMAL|PROCESSING_DELAY|INTERMITTENT_FAILURE|FAIL_BEFORE_PROCESSING|FAIL_AFTER_LEDGER_WRITE_BEFORE_OFFSET_COMMIT`
- `GET /admin/status?eventId=...`

Shared event contract:

`PaymentCompletedEvent` version `1` with `eventId`, `eventVersion`,
`paymentId`, `requestId`, `runId`, `accountId`, `merchantId`, `amount`,
`currency`, `idempotencyKey`, and `completedAt`.

## Configuration

The default YAML lives at `src/main/resources/experiment-runner.yml`.
It supports:

- service base URLs
- scenario list
- request count
- concurrency
- iterations
- warmup count
- health and request timeouts
- output directory
- payload values
- idempotency-key strategy
- delay between scenarios
- Docker-only scenario enablement

Command-line overrides:

```powershell
java -jar experiment-runner/target/experiment-runner.jar `
  --config experiment-runner/src/main/resources/experiment-runner.yml `
  --scenario baseline `
  --run-id local-baseline-001 `
  --output-dir results
```

You can also run through Maven:

```powershell
mvn -pl experiment-runner -am package
java -jar experiment-runner/target/experiment-runner.jar --scenario baseline --run-id local-baseline-001
```

## Scenario Families

- Baseline: `NORMAL` Fraud, `BASELINE` Payment resilience, `NONE` HTTP
  idempotency, `IDEMPOTENT` consumer, `NORMAL` consumer fault mode.
- Fraud latency and fault propagation: `SLOW`, `VARIABLE_LATENCY`,
  `INTERMITTENT_FAILURE`, `HTTP_ERROR`, and `TIMEOUT`.
- Retry amplification: compares `BASELINE`, `NAIVE_RETRY`, and `CONTROLLED`
  modes using observed Fraud calls and response retry counts.
- HTTP idempotency: `NONE`, `NON_ATOMIC`, and `ATOMIC` with sequential
  duplicates, concurrent same-key requests, changed-payload requests, and
  restart-replay scenarios marked skipped unless external restart orchestration
  is provided in the future.
- Kafka redelivery: `NON_IDEMPOTENT` and `IDEMPOTENT` consumer modes with
  `FAIL_AFTER_LEDGER_WRITE_BEFORE_OFFSET_COMMIT`. These scenarios require real
  Kafka at `localhost:9092` and are skipped unless Docker scenarios are enabled.
- Combined: Fraud latency plus controlled retries, `ATOMIC` HTTP idempotency,
  and an `IDEMPOTENT` Event Consumer.

## Output

Each run writes to a new `results/<run-id>/` directory. Existing run directories
are never overwritten.

Files:

- `run-metadata.json`
- `environment.json`
- `requests.csv`
- `requests.json`
- `metrics-before.json`
- `metrics-after.json`
- `scenario-summary.csv`
- `scenario-summary.json`
- `failures.json`

`requests.csv` includes at least:

`run_id`, `scenario_id`, `iteration`, `request_index`, `request_id`,
`idempotency_key`, `event_id`, `start_time`, `end_time`, `latency_ms`,
`http_status`, `success`, `payment_id`, `duplicate`, `error_type`,
`error_message`, `fraud_mode`, `resilience_mode`, `idempotency_mode`,
`consumer_mode`, `consumer_fault_mode`, `concurrency`.

`scenario-summary.csv` includes:

`run_id`, `scenario_id`, `total_requests`, `successful_requests`,
`failed_requests`, `success_rate`, `minimum_latency_ms`, `maximum_latency_ms`,
`mean_latency_ms`, `median_latency_ms`, `p95_latency_ms`, `p99_latency_ms`,
`distinct_payment_ids`, `duplicate_responses`, `conflicts`,
`observed_fraud_calls`, `retry_amplification_factor`, `ledger_entries`,
`duplicate_ledger_effects`, `prevented_duplicates`, `scenario_status`,
`skip_reason`.

The JSON files preserve the full raw response body and raw Actuator metric
payloads. Missing measurements remain absent or blank; the runner does not fill
them with assumed values.

## Docker Dependency

Kafka redelivery scenarios depend on the repository Docker Compose Kafka broker:

```powershell
docker compose up -d kafka kafka-init
java -jar experiment-runner/target/experiment-runner.jar `
  --scenario kafka-redelivery-idempotent `
  --run-id kafka-redelivery-idempotent-001
```

If Docker-only scenarios are disabled, or if Kafka is unavailable on
`localhost:9092`, those scenarios are written as `SKIPPED` with a concrete
reason. They are not reported as passed.

## Reproducibility Guidance

- Use explicit `--run-id` values for repeatable directory names.
- Commit or record service code before runtime experiments.
- Keep generated `results/`, runtime H2 databases, Kafka volumes, and logs out
  of git.
- Treat `scenario-summary.*` as descriptive convenience only. Use
  `requests.json`, `requests.csv`, and the metric snapshot JSON files as the
  source of truth for future analysis.
