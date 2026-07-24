# Architecture Decisions

## Scope

This document records the architecture for the integrated reliability
experiment. The current checkpoint includes Payment Service HTTP idempotency,
payment persistence, Kafka payment-event publication, the shared event contract,
Event Consumer duplicate-effect experiments, metrics, tests, and local H2/Kafka
runtime defaults.

The implementation intentionally keeps unsafe baselines alongside safer
treatments so the experiment can compare behavior under duplicate HTTP requests,
concurrent execution, Kafka redelivery, and injected downstream faults.

## Payment HTTP Idempotency

Payment Service supports three runtime idempotency modes:

- `NONE`: every valid payment request executes independently, creates a new
  payment record, and ignores the `Idempotency-Key` header for duplicate
  prevention.
- `NON_ATOMIC`: intentionally unsafe research baseline. The service looks up
  the key, executes the payment, then stores the result. Sequential duplicates
  replay the stored result, but concurrent duplicates can race and create
  multiple payment records.
- `ATOMIC`: production-style research treatment. The service reserves the
  idempotency key before payment execution. Only the reservation owner executes
  the payment.

`NON_ATOMIC` must remain unsafe because it demonstrates why lookup-then-execute
idempotency is insufficient under concurrency.

## Reservation States

Atomic idempotency records use:

```text
IN_PROGRESS
COMPLETED
FAILED
```

The normal transition is `IN_PROGRESS -> COMPLETED`. A downstream or internal
payment failure moves the record to `FAILED` with a stored failure reason.
Failed records for the same fingerprint are retryable: the next same-payload
request can re-reserve the key and execute again, so a transient failure does
not permanently block the key. A different fingerprint always returns HTTP 409.

The atomic reservation protocol is:

1. Compute the deterministic request fingerprint.
2. Reserve `idempotency_key` with a unique database constraint, status
   `IN_PROGRESS`, owner token, and stale deadline.
3. Execute payment only after ownership is established.
4. Re-lock the row, verify owner token and `IN_PROGRESS`, store the response,
   and move to `COMPLETED` or `FAILED`.
5. Replay `COMPLETED` rows for the same fingerprint with `duplicate=true`.

Same-JVM same-key requests first use a bounded stripe lock to avoid local H2
write-lock starvation. This does not replace the persisted reservation. It only
keeps local contenders from repeatedly polling the same H2 row while the owner
is finishing. Cross-process correctness still depends on the database unique
key, owner token, and stale recovery.

`IN_PROGRESS` handling is bounded by
`payment.idempotency.in-progress-wait-timeout` and polls with
`payment.idempotency.in-progress-poll-interval`. Stale reservations are
identified by `expires_at`; a stale row is marked failed for audit and then
re-reserved by the current request.

## Fingerprint Contract

The Payment Service fingerprint is SHA-256 over a canonical string containing:

- trimmed account ID
- trimmed merchant ID
- normalized amount
- uppercase trimmed currency

It excludes request ID, run ID, timestamps, generated payment ID, retry count,
resilience mode, and Kafka metadata. Adding experiment metadata to the
fingerprint would break equivalence between HTTP duplicate handling and event
processing observations.

## Payment Persistence

Payment records and idempotency records are stored through Spring Data JPA.
`payments.payment_id` and `idempotency_records.idempotency_key` are unique.
The idempotency row stores status, fingerprint, owner token,
created/updated/completed/stale timestamps, failure reason, and the response
fields needed for replay.

Local execution and tests use H2. H2 is acceptable for local research runs and
single-process tests, but H2 concurrency, isolation, file locking, and storage
durability are not PostgreSQL behavior. Do not claim PostgreSQL or production
database results unless the same scenarios are executed against that database.

## Payment Producer

Payment Service publishes `PaymentCompletedEvent` only for newly executed
approved payments:

- `NONE`: each independently successful approved payment may publish its own
  event.
- `NON_ATOMIC`: each genuinely executed approved payment may publish; a stored
  response replay must not publish.
- `ATOMIC`: only the reservation owner publishes, and only after the owned
  reservation is completed successfully; a replay of a stored response must not
  publish.

Payment Service does not publish for validation failure, payload mismatch,
missing idempotency key, fraud rejection, timeout, downstream HTTP failure,
connection refusal, circuit-open rejection, bulkhead rejection, failed payment,
or duplicate replay.

Producer configuration uses local Kafka bootstrap servers at `localhost:9092`,
JSON serialization for `PaymentCompletedEvent`, `acks=all`, and bounded producer
timeouts for local experiments. Publication can be disabled with
`payment.events.enabled=false`; the default topic is `payment-events`.

This is direct publication, not a transactional outbox. Payment database state,
idempotency state, and Kafka publication are not committed atomically. Kafka
producer settings and producer idempotence do not close the database/Kafka
dual-write window. A transactional outbox remains the preferred design if the
experiment is extended into production-grade durable payment messaging.

## Kafka Event Contract

Producer and consumer share the `event-contract` module and the stable
`PaymentCompletedEvent` record.

Schema version: `1`.

Fields:

- `eventId`
- `eventVersion`
- `paymentId`
- `requestId`
- `runId`
- `accountId`
- `merchantId`
- `amount`
- `currency`
- `idempotencyKey`
- `completedAt`

Local Kafka is defined in `docker-compose.yml` with
`confluentinc/cp-kafka:7.6.1`, one broker/controller process, KRaft mode, no
ZooKeeper, deterministic host port `9092`, and a named `kafka-data` volume.
The local `payment-events` topic uses one partition, replication factor `1`,
delete cleanup, and seven-day retention.

## Local Runtime Infrastructure

Docker Compose is the reproducible local orchestrator for complete testbed
runs. It is deliberately scoped to a laptop-friendly runtime and is not a
production deployment design.

Compose starts:

- Kafka in KRaft mode on host port `9092` and internal listener `kafka:29092`.
- `kafka-init`, which creates `payment-events` and exits successfully.
- Fraud Service on `8081`.
- Payment Service on `8080`.
- Event Consumer on `8082`.

Health-based startup ordering is used where Docker Compose supports it:
Payment Service waits for Kafka, topic initialization, and Fraud Service
health. Event Consumer waits for Kafka and topic initialization. Fraud Service
has no Kafka dependency.

Service images are built from per-service Dockerfiles using root repository
context and Maven reactor module selection. The Dockerfiles do not copy host
`target/` directories. They build deterministic service artifacts inside the
builder stage, copy the known final jar name into a Java 21 runtime image, run
as a non-root user, include actuator-based health checks, avoid embedded
credentials, and set bounded JVM container options.

The Docker profile keeps container networking distinct from local Maven
defaults:

- Payment calls Fraud Service at `http://fraud-service:8081`.
- Payment and Event Consumer use Kafka bootstrap server `kafka:29092`.
- Host access to Kafka remains `localhost:9092`.
- Payment H2 files live in the `payment-service-data` volume.
- Event Consumer H2 files live in the `event-consumer-data` volume.

Hybrid mode is intentionally supported: Kafka runs through Docker Compose while
the three Java services run locally through Maven. In that mode the default
application configuration continues to use `localhost` service URLs and
separate local H2 paths under `./data`.

Runtime verification is script-driven. Fraud and Payment expose admin endpoints
for mode changes. Event Consumer does not expose an admin mutation endpoint;
its mode and fault mode are process startup properties. Event reachability and
ledger effects are therefore verified through existing actuator metrics:
`event.consumer.events.received.total` and
`event.consumer.ledger.effects.created.total`.

Cleanup defaults preserve named Docker volumes. Deleting Kafka and H2 state is
an explicit cleanup action, not part of normal shutdown.

## Event Consumer

The Event Consumer supports two modes:

- `NON_IDEMPOTENT`: every delivery writes a `ledger_entries` row. Duplicate
  Kafka delivery may create duplicate ledger effects. This is the intentional
  unsafe baseline.
- `IDEMPOTENT`: a `processed_events` reservation with a unique `event_id` and
  the ledger write happen in the same database transaction. A redelivered event
  collides with the processed-event unique constraint and does not create a
  second ledger effect.

`EventPersistenceService` uses `TransactionTemplate` so the processed-event
reservation and ledger write are covered by a real database transaction even
when called from the Kafka listener service. The post-ledger-write fault is
injected after that transaction returns and before the Kafka acknowledgment is
made.

Fault modes:

- `NORMAL`
- `PROCESSING_DELAY`
- `INTERMITTENT_FAILURE`
- `FAIL_BEFORE_PROCESSING`
- `FAIL_AFTER_LEDGER_WRITE_BEFORE_OFFSET_COMMIT`

The Event Consumer also uses H2 locally:

- runtime default: `jdbc:h2:file:./data/event-consumer`
- tests: in-memory H2 databases

Runtime H2 state survives Event Consumer process restart because it is file
backed. This is still not a production database recommendation.

## Offsets And Redelivery

The consumer disables Kafka auto-commit and uses manual immediate
acknowledgment:

- `spring.kafka.consumer.enable-auto-commit=false`
- `spring.kafka.listener.ack-mode=manual_immediate`
- listener calls `Acknowledgment.acknowledge()` only after processing returns
- `DefaultErrorHandler` uses fixed backoff from
  `event.consumer.retry-backoff-ms`
- no dead-letter topic is configured

If processing throws, the offset is not acknowledged. Kafka and Spring Kafka
seek and redeliver the record. A permanently failing record blocks that
partition until configuration is changed or the service is stopped and
restarted in a non-failing mode.

No broad exactly-once claim is made. The implemented guarantee is limited to
event-level idempotent ledger effects in the consumer database.

## Genuine Redelivery Procedure

This procedure uses a real Kafka delivery, a real committed ledger write, and a
real uncommitted offset. Do not call the handler twice for the primary
experiment.

1. Start Kafka with `docker compose up -d kafka kafka-init`.
2. Start Fraud Service and Payment Service in separate terminals.
3. Start Event Consumer with a long retry backoff:
   `--event.consumer.mode=NON_IDEMPOTENT --event.consumer.fault-mode=FAIL_AFTER_LEDGER_WRITE_BEFORE_OFFSET_COMMIT --event.consumer.retry-backoff-ms=30000`.
4. Submit one successful payment to Payment Service.
5. Wait until `event.consumer.failure.before.commit.total` increments or the
   failure log appears.
6. Stop the Event Consumer process externally before the retry backoff expires.
7. Restart Event Consumer with `--event.consumer.fault-mode=NORMAL`.
8. Kafka redelivers the uncommitted record. In `NON_IDEMPOTENT`, a second
   ledger row may be created. In `IDEMPOTENT`, the unique processed-event
   reservation prevents a second ledger effect.

Repeat with `--event.consumer.mode=IDEMPOTENT` to show duplicate prevention.

## Metrics

Payment Service metrics:

- `payment.requests.success.total`
- `payment.requests.fraud_rejected.total`
- `payment.events.published.total`
- `payment.events.publication.failures.total`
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

Event Consumer metrics:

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

The Experiment Runner should collect metrics from `/actuator/metrics` or
`/actuator/prometheus` and preserve metric names.

## Experiment Runner

The `experiment-runner` module is a Java 21 command-line application, not a web
service. It exists to orchestrate reproducible scenario execution and produce
raw, auditable observations. It deliberately stops at descriptive summaries:
future analysis code must perform any statistical testing, visualization, or
paper-facing interpretation.

The runner records:

- `run-metadata.json`: run ID, timestamps, git branch/commit where available,
  service info where available, and the effective YAML configuration.
- `environment.json`: Java and OS metadata.
- `requests.csv` and `requests.json`: every request response, latency,
  idempotency key, payment ID, retry count, duplicate flag, error category, and
  raw response body.
- `metrics-before.json` and `metrics-after.json`: raw Actuator metric payloads
  and service status snapshots per scenario.
- `scenario-summary.csv` and `scenario-summary.json`: descriptive aggregate
  counts and latency percentiles only.
- `failures.json`: skipped scenarios, health/config failures, and interrupted
  execution records.

Runtime control contracts used by the runner:

- Fraud Service: `GET|POST /admin/mode`, `GET|POST /admin/config`,
  `POST /fraud/check`, and Actuator health/metrics/info.
- Payment Service: `GET|POST /admin/resilience-mode`,
  `GET|POST /admin/idempotency-mode`, `GET /admin/status`, `POST /payments`,
  and Actuator health/metrics/info.
- Event Consumer: `GET|POST /admin/mode`, `GET|POST /admin/fault-mode`,
  `GET /admin/status`, and Actuator health/metrics/info.

`GET /admin/status` was added to Payment Service to expose payment and
idempotency row counts for audit snapshots. Event Consumer admin/status
endpoints were added to expose runtime mode/fault control plus ledger and
processed-event row counts. These endpoints do not alter payment processing,
idempotency decisions, event persistence, offset acknowledgment, or metric
semantics.

Kafka redelivery scenarios remain Docker/runtime-dependent. If Docker-only
scenarios are disabled or Kafka is not reachable at `localhost:9092`, the runner
writes `SKIPPED` with a concrete reason instead of fabricating a result.

## Known Limitations

- `NON_ATOMIC` HTTP idempotency and `NON_IDEMPOTENT` event consumption are
  intentionally unsafe baselines.
- H2 is used for local repeatability, not as evidence of production database
  behavior.
- Payment persistence, idempotency persistence, and Kafka publication are not
  atomically committed together.
- No dead-letter topic is configured; permanent consumer failures block the
  partition.
- Local Kafka uses a single broker and one-partition topic, so it does not
  demonstrate multi-broker availability or partition rebalancing behavior.
- Embedded Kafka tests do not replace Docker/KRaft runtime verification.
- The Experiment Runner records raw observations and descriptive summaries
  only. It does not compute inferential statistics or research conclusions.
