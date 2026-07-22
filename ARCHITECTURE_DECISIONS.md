# Architecture Decisions

## ADR-001: Local Kafka Uses Single-Node KRaft

Decision: local Kafka is defined in `docker-compose.yml` with
`confluentinc/cp-kafka:7.6.1`, one broker/controller process, KRaft mode, no
ZooKeeper, and deterministic host port `9092`.

Rationale: the experiment needs real Kafka offsets, consumer groups, redelivery,
and broker-backed topic state without operating a multi-node cluster on a
laptop. The compose file uses a named `kafka-data` volume so topic and offset
state survive container restart until `docker compose down --volumes` is run.

Topic: `payment-events`, one partition, replication factor `1`, delete cleanup,
seven-day local retention.

## ADR-002: Shared Payment Event Contract

Decision: producer and consumer share `event-contract` and the stable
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

Rationale: a tiny shared contract avoids incompatible producer and consumer DTOs
without coupling business behavior between services.

## ADR-003: Payment Producer Is Direct Publication, Not Outbox

Decision: Payment Service publishes one `PaymentCompletedEvent` only after a
successful approval path. It does not publish for validation failure, fraud
rejection, timeout, downstream HTTP failure, connection refusal, circuit-open
rejection, bulkhead rejection, or failed payment.

The starting Payment Service commit has no local payment persistence repository
or payment database transaction. Because there is no existing payment table to
attach an outbox to, this implementation uses direct post-success Kafka
publication and records publication success/failure metrics:

- `payment.events.published.total`
- `payment.events.publication.failures.total`

This is a dual-write consistency model if a payment database is later added:
the payment state and Kafka event are not atomic. Kafka producer settings and
producer idempotence do not solve the database/Kafka dual-write window. A
transactional outbox should be preferred when durable Payment Service
persistence is introduced.

## ADR-004: Consumer Deduplication Is Transactional

Decision: the Event Consumer supports two modes:

- `NON_IDEMPOTENT`: every delivery writes a `ledger_entries` row. Duplicate
  Kafka delivery may create duplicate ledger effects. This is the intentional
  unsafe baseline.
- `IDEMPOTENT`: a `processed_events` reservation with a unique `event_id` and
  the ledger write happen in the same database transaction. A redelivered event
  collides with the processed-event unique constraint and does not create a
  second ledger effect.

Implementation: `EventPersistenceService` uses `TransactionTemplate` so the
reservation and ledger write are covered by a real transaction even when called
from the listener service. The post-write fault is injected after the transaction
returns and before the Kafka acknowledgment is made.

## ADR-005: Offset And Redelivery Strategy

Decision: the consumer disables Kafka auto-commit and uses manual immediate
acknowledgment:

- `spring.kafka.consumer.enable-auto-commit=false`
- `spring.kafka.listener.ack-mode=manual_immediate`
- listener calls `Acknowledgment.acknowledge()` only after processing returns
- `DefaultErrorHandler` uses fixed backoff from
  `event.consumer.retry-backoff-ms`
- no dead-letter topic is configured

If processing throws, the offset is not acknowledged. Kafka/Spring Kafka seeks
and redelivers the record. A permanently failing record blocks that partition
until configuration is changed or the service is stopped and restarted in a
non-failing mode.

No broad "exactly once" claim is made. The implemented guarantee is limited to
event-level idempotent ledger effects in the consumer database.

## ADR-006: Persistence Scope

Decision: the Event Consumer uses H2 locally:

- runtime default: `jdbc:h2:file:./data/event-consumer`
- tests: in-memory H2 databases

Runtime H2 state survives Event Consumer process restart because it is file
backed. It is not a production database recommendation. H2 locking, isolation,
storage durability, and operational behavior differ from production databases
such as PostgreSQL.

## ADR-007: Metrics Contract

Stable metric names:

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
- `payment.events.published.total`
- `payment.events.publication.failures.total`

The Experiment Runner should collect metrics from `/actuator/metrics` or
`/actuator/prometheus` and preserve metric names.

