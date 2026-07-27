# Reliability Experiment Protocol V1

This protocol defines the version-1 experimental plan for the local reliability
research platform. It is a protocol and execution matrix only. It does not
contain measured results, statistical conclusions, or inferred research claims.

The protocol is bound to the implemented contracts in this repository:
Fraud Service, Payment Service, Event Consumer, shared event contract, and
Experiment Runner. All named modes, endpoints, metrics, and output files below
exist in the inspected code or runner documentation.

## Research Questions

1. How does downstream Fraud Service degradation propagate into Payment Service
   latency and failures?
2. How do naive retries compare with controlled resilience mechanisms?
3. How do `NONE`, `NON_ATOMIC`, and `ATOMIC` idempotency modes affect duplicate
   payment execution?
4. How do `NON_IDEMPOTENT` and `IDEMPOTENT` consumers behave under genuine Kafka
   redelivery?
5. Does the combined reliability configuration prevent duplicate financial and
   ledger effects under dependency pressure?

## Implemented Runtime Contracts

Fraud Service modes:

- `NORMAL`
- `SLOW`
- `VARIABLE_LATENCY`
- `INTERMITTENT_FAILURE`
- `HTTP_ERROR`
- `TIMEOUT`

Payment Service resilience modes:

- `BASELINE`
- `NAIVE_RETRY`
- `CONTROLLED`
- `COORDINATED`

`COORDINATED` is implemented as a runtime mode, but the Payment Service README
states that it currently behaves like `CONTROLLED` and is a placeholder for
later integration. V1 may execute it, but must not claim a distinct mechanism
unless the implementation changes.

Payment Service idempotency modes:

- `NONE`
- `NON_ATOMIC`
- `ATOMIC`

Event Consumer modes:

- `NON_IDEMPOTENT`
- `IDEMPOTENT`

Event Consumer fault modes:

- `NORMAL`
- `PROCESSING_DELAY`
- `INTERMITTENT_FAILURE`
- `FAIL_BEFORE_PROCESSING`
- `FAIL_AFTER_LEDGER_WRITE_BEFORE_OFFSET_COMMIT`

V1 executable matrices use `NORMAL`, `INTERMITTENT_FAILURE`, and
`FAIL_AFTER_LEDGER_WRITE_BEFORE_OFFSET_COMMIT` for completed scenario
comparisons. `PROCESSING_DELAY` has no runner-level parameter override in V1,
and `FAIL_BEFORE_PROCESSING` intentionally blocks ledger completion without
external remediation, so they remain documented implemented modes but are not
part of the main V1 comparison matrix.

Service endpoints used by the runner:

- Fraud Service: `GET /actuator/health`, `GET /actuator/metrics`,
  `GET /actuator/metrics/{metricName}`, `GET /actuator/info`,
  `GET|POST /admin/mode`, `GET|POST /admin/config`, `POST /fraud/check`.
- Payment Service: `GET /actuator/health`, `GET /actuator/metrics`,
  `GET /actuator/metrics/{metricName}`, `GET /actuator/info`,
  `GET|POST /admin/resilience-mode`, `GET|POST /admin/idempotency-mode`,
  `GET|POST /admin/ablation-cell`, `GET /admin/status`, `POST /payments`.
- Event Consumer: `GET /actuator/health`, `GET /actuator/metrics`,
  `GET /actuator/metrics/{metricName}`, `GET /actuator/info`,
  `GET|POST /admin/mode`, `GET|POST /admin/fault-mode`,
  `GET /admin/status`.

## Independent Variables

V1 uses only implemented Experiment Runner variables:

- Fraud mode.
- Resilience mode.
- Idempotency mode.
- Consumer mode.
- Consumer fault mode.
- Request count.
- Concurrency.
- Iteration.
- Warm-up count.

The Event Consumer topic is controlled, not varied. Payload values are
controlled except for the explicit changed-payload duplicate idempotency
scenarios.

## Dependent Variables

Runner summaries, request observations, status snapshots, and metric deltas
support these dependent variables:

- Success rate.
- Failure rate.
- Mean latency.
- Median latency.
- p95 latency.
- p99 latency.
- Fraud call count.
- Retry amplification factor.
- Distinct payment IDs.
- Duplicate responses.
- Duplicate payment execution.
- Conflict count.
- Ledger entries.
- Duplicate ledger effects.
- Prevented duplicates.
- Consumer redeliveries.
- Service metrics.

The runner records descriptive data only. Any future statistical testing,
confidence intervals, model fitting, or paper-facing conclusions must be
implemented outside the runner and must consume raw output files.

## Metrics Captured

The runner captures all available Actuator metrics before and after each
scenario. V1 analysis should prioritize these stable names:

Fraud Service:

- `fraud.requests.total`
- `fraud.requests.received`
- `fraud.requests.inflight`
- `fraud.fault.delay.injected`
- `fraud.fault.error.injected`
- `fraud.processing.latency`
- Tomcat metrics such as `tomcat.threads.busy`,
  `tomcat.threads.current`, and `tomcat.threads.config.max`.

Payment Service:

- `payment.requests.total`
- `payment.requests.success.total`
- `payment.requests.fraud_rejected.total`
- `payment.downstream.http_5xx.total`
- `payment.downstream.connection_refused.total`
- `payment.downstream.connection_acquisition_timeout.total`
- `payment.downstream.timeouts.total`
- `payment.resilience.circuit_open.rejections.total`
- `payment.resilience.bulkhead.rejections.total`
- `payment.latency`
- `payment.fraud.client.latency`
- `payment.fraud.calls.per_payment`
- `payment.retries.per_payment`
- `payment.retry.amplification.factor`
- `payment.requests.active`
- `payment.httpclient.pool.leased`
- `payment.httpclient.pool.available`
- `payment.httpclient.pool.pending`
- `payment.httpclient.pool.max`
- `payment.circuitbreaker.state`
- `payment.circuitbreaker.failure.rate`
- `payment.circuitbreaker.slow.call.rate`
- `payment.circuitbreaker.successful.calls`
- `payment.circuitbreaker.failed.calls`
- `payment.circuitbreaker.slow.calls`
- `payment.circuitbreaker.rejected.calls`
- `payment.bulkhead.available.capacity`
- `payment.bulkhead.active.calls`
- `payment.bulkhead.queue.depth`
- `payment.idempotency.lookups.total`
- `payment.idempotency.lookup.hits.total`
- `payment.idempotency.reservations.new.total`
- `payment.idempotency.reservations.conflicts.total`
- `payment.idempotency.reservations.failures.total`
- `payment.idempotency.responses.completed_replays.total`
- `payment.idempotency.fingerprints.conflicts.total`
- `payment.idempotency.in_progress.encounters.total`
- `payment.idempotency.failed.reservations.total`
- `payment.idempotency.stale.reservations.total`
- `payment.idempotency.duplicate.executions.total`
- `payment.idempotency.prevented.duplicate.executions.total`
- `payment.idempotency.lookup.latency`
- `payment.idempotency.reservation.latency`
- `payment.idempotency.concurrent.wait.duration`
- `payment.records.created.total`

Event Consumer:

- `event.consumer.events.received.total`
- `event.consumer.events.unique.total`
- `event.consumer.events.redeliveries.total`
- `event.consumer.processing.success.total`
- `event.consumer.processing.failure.total`
- `event.consumer.ledger.effects.created.total`
- `event.consumer.ledger.effects.duplicate.total`
- `event.consumer.ledger.effects.prevented.total`
- `event.consumer.failure.before.commit.total`
- `event.consumer.processing.latency`
- `event.consumer.lag`
- `event.consumer.current.offset`
- `event.consumer.backlog.drain.duration`

## Controls

Each V1 run must control:

- Same application commit for all services and the runner.
- Same Docker images when running Compose or Kafka-dependent scenarios.
- Same machine and operating environment for compared scenarios.
- Same payload account ID, merchant ID, amount, changed amount, and currency.
- Same Kafka topic: `payment-events`.
- Clean or controlled Payment Service and Event Consumer database state.
- Warm-up requests excluded from measured request rows.
- Fixed request counts within each stage unless a scenario overrides them.
- Fixed concurrency within each stage unless a scenario overrides it.
- Unique run IDs.
- Unique request IDs generated by the runner.
- Unique idempotency keys, except in duplicate-intent scenarios that use
  `SAME_PER_SCENARIO`.
- Experiment order policy: execute scenarios in YAML order for reproducibility;
  randomization may be added in a future protocol only if the resulting order is
  recorded in metadata.

## Scenario Configurations

The executable V1 configurations live under `experiment-runner/config/`.

`smoke-v1.yml`:

- 6 scenarios.
- One iteration.
- Low request counts.
- Includes baseline, slow Fraud degradation, retry comparison, atomic
  concurrent idempotency, and an idempotent Kafka redelivery scenario marked
  Docker-dependent.

`pilot-v1.yml`:

- 14 scenarios.
- At least three iterations.
- Moderate request counts.
- Includes all implemented scenario families: baseline, fraud fault,
  retry amplification, HTTP idempotency, restart replay marker,
  Kafka redelivery, and combined.

`full-matrix-v1.yml`:

- 42 scenarios.
- Five iterations as a V1 protocol choice, not a universal statistical
  requirement.
- Covers all implemented Fraud modes and all implemented Payment resilience
  modes through targeted fault/resilience comparisons.
- Covers `NONE`, `NON_ATOMIC`, and `ATOMIC` idempotency under sequential,
  concurrent, changed-payload, and restart-replay markers.
- Covers `NON_IDEMPOTENT` and `IDEMPOTENT` Event Consumer modes under genuine
  Kafka redelivery.
- Includes combined controlled resilience, atomic HTTP idempotency, and
  idempotent ledger consumption under Fraud pressure.

## Comparison Groups

Stable comparison groups used in the V1 YAML files:

- `healthy-baseline`
- `healthy-resilience-overhead`
- `fraud-slow-comparison`
- `fraud-http-error-comparison`
- `fraud-timeout-controlled`
- `fraud-slow-resilience`
- `fraud-variable-latency-resilience`
- `fraud-intermittent-resilience`
- `fraud-http-error-resilience`
- `fraud-timeout-resilience`
- `http-idempotency-sequential`
- `http-idempotency-concurrency`
- `http-idempotency-payload-conflict`
- `http-idempotency-restart-replay`
- `kafka-redelivery`
- `kafka-post-ledger-redelivery`
- `kafka-intermittent-redelivery`
- `combined-controlled-atomic-idempotent`
- `combined-slow-controlled-atomic-consumer`
- `combined-timeout-controlled-atomic-consumer`

Scenario names encode intended configuration only. They must not encode
measured outcomes.

## Repetition Plan

Smoke stage:

- Run first after a clean build and healthy local runtime.
- Use `smoke-v1.yml`.
- One iteration by protocol choice.
- Purpose: parser and runtime wiring check, not analysis.

Pilot stage:

- Run after smoke succeeds.
- Use `pilot-v1.yml`.
- Minimum three iterations by protocol choice.
- Purpose: verify output completeness, skip behavior, runtime duration, and
  data quality before the full matrix.

Full stage:

- Run only after reviewing pilot outputs and confirming database state policy.
- Use `full-matrix-v1.yml`.
- Five iterations by protocol choice.
- Purpose: produce the full V1 descriptive dataset.

Warm-up treatment:

- Warm-up requests are configured through `warmupCount`.
- Warm-up requests execute before the measured batch.
- Warm-up observations are not appended to `requests.csv` by the runner.

Failed-run handling:

- Preserve the raw run directory.
- Do not edit raw files.
- Record failure details from `failures.json`.
- Re-run with a new `runId` after fixing runtime preconditions.

Skipped-run handling:

- Skipped scenarios remain in `scenario-summary.*` with
  `scenario_status=SKIPPED`.
- `skip_reason` is required and must be preserved.
- Docker-only scenarios may be skipped when Docker scenarios are disabled or
  Kafka is unavailable.
- Restart replay scenarios are skipped by the runner unless external restart
  orchestration is added.

Outlier policy:

- Do not delete, replace, or manually correct raw observations.
- Mark analysis-level exclusions in a separate derived analysis artifact.
- Keep the original raw files authoritative.

Raw-data policy:

- No manual editing of raw data.
- Missing metrics remain missing.
- Null is not zero.
- Summaries are derived convenience views.

## Runtime Boundaries

The full matrix must not be executed as part of build validation. Parser-only
and mock tests are allowed.

Kafka redelivery scenarios require a real Kafka broker on `localhost:9092`.
The runner marks Docker-only scenarios as skipped when Kafka is unavailable.

Restart replay scenarios are present as protocol markers because the
configuration model supports `requiresExternalRestart`. They are not executed
without external lifecycle orchestration and must retain their skip reason.

## Known Protocol Limitations

- The platform uses local H2 persistence for local runs; V1 does not claim
  PostgreSQL or production database behavior.
- Local Kafka is a single-broker, one-topic runtime.
- Payment persistence, idempotency persistence, and Kafka publication are not a
  transactional outbox.
- `COORDINATED` is currently behaviorally equivalent to `CONTROLLED`.
- The runner records descriptive summaries only.
- The matrix does not model CPU-bound Fraud degradation, garbage collection
  pressure, database lock contention, or disk I/O pressure.
