# Event Consumer

Standalone Spring Boot Kafka consumer for payment-event redelivery and
duplicate-ledger-effect experiments.

## Runtime

- Port: `8082`
- Topic: `payment-events`
- Consumer group: `event-consumer-group`
- Default mode: `IDEMPOTENT`
- Default fault mode: `NORMAL`
- Local database: `jdbc:h2:file:./data/event-consumer`

Start:

```powershell
mvn -pl event-consumer spring-boot:run
```

Health and metrics:

```powershell
Invoke-RestMethod http://localhost:8082/actuator/health
Invoke-RestMethod http://localhost:8082/actuator/metrics/event.consumer.events.received.total
Invoke-RestMethod http://localhost:8082/actuator/prometheus
```

## Configuration

Common overrides:

```powershell
mvn -pl event-consumer spring-boot:run "-Dspring-boot.run.arguments=--event.consumer.mode=NON_IDEMPOTENT --event.consumer.fault-mode=NORMAL"
mvn -pl event-consumer spring-boot:run "-Dspring-boot.run.arguments=--event.consumer.mode=IDEMPOTENT --event.consumer.fault-mode=FAIL_AFTER_LEDGER_WRITE_BEFORE_OFFSET_COMMIT --event.consumer.retry-backoff-ms=30000"
```

Modes:

- `NON_IDEMPOTENT`: every delivery creates a ledger row.
- `IDEMPOTENT`: `processed_events.event_id` reservation and ledger write are
  atomic in one database transaction.

Fault modes:

- `NORMAL`
- `PROCESSING_DELAY`
- `INTERMITTENT_FAILURE`
- `FAIL_BEFORE_PROCESSING`
- `FAIL_AFTER_LEDGER_WRITE_BEFORE_OFFSET_COMMIT`

The post-ledger fault is thrown after the database transaction commits and
before `Acknowledgment.acknowledge()`. That leaves the Kafka offset uncommitted.

## Offset Behavior

The consumer is configured with:

- auto commit disabled
- manual immediate acknowledgment
- max poll records set to `1`
- fixed retry backoff
- no dead-letter topic

On listener failure, the offset is not committed and Kafka redelivers the same
record. A poison record blocks the partition because no dead-letter topic is
configured.

## Genuine Redelivery Procedure

This procedure uses a real Kafka delivery, a real committed ledger write, and a
real uncommitted offset. Do not call the handler twice for the primary
experiment.

1. Start Kafka:

   ```powershell
   docker compose up -d kafka kafka-init
   ```

2. Start Fraud Service and Payment Service in separate terminals.

3. Start Event Consumer with a long retry backoff so there is time to stop it
   after the injected failure:

   ```powershell
   mvn -pl event-consumer spring-boot:run "-Dspring-boot.run.arguments=--event.consumer.mode=NON_IDEMPOTENT --event.consumer.fault-mode=FAIL_AFTER_LEDGER_WRITE_BEFORE_OFFSET_COMMIT --event.consumer.retry-backoff-ms=30000"
   ```

4. Submit one successful payment to Payment Service.

5. Wait until `event.consumer.failure.before.commit.total` increments or the
   failure log appears.

6. Stop the Event Consumer process externally before the retry backoff expires.

7. Restart Event Consumer with `--event.consumer.fault-mode=NORMAL`.

8. Kafka redelivers the uncommitted record. In `NON_IDEMPOTENT`, a second
   ledger row may be created. In `IDEMPOTENT`, the unique processed-event
   reservation prevents a second ledger effect.

Repeat the same procedure with `--event.consumer.mode=IDEMPOTENT` to show
duplicate prevention.

## Persistence Tables

`ledger_entries` records ledger effects. It intentionally does not have a unique
constraint on `event_id` so `NON_IDEMPOTENT` mode can demonstrate duplicate
effects.

`processed_events` records processed event reservations. It has a unique
constraint on `event_id`; in `IDEMPOTENT` mode, the reservation and ledger write
are committed in one transaction.

## Metrics

Consumer metrics:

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

Producer metrics exposed by Payment Service:

- `payment.events.published.total`
- `payment.events.publication.failures.total`

## Tests

```powershell
mvn -pl event-consumer -am clean verify
```

Test categories:

- contract serialization/version tests in `event-contract`
- database and fault-mode tests in `PaymentEventConsumerServiceTest`
- embedded Kafka redelivery tests in `KafkaRedeliveryIntegrationTest`
- opt-in Docker Kafka smoke test in `KafkaDockerIntegrationTest`

Docker tests require:

```powershell
mvn -pl event-consumer -am verify "-Ddocker.tests.enabled=true"
```

## Known Limitations

- Local H2 is convenient for tests and demos, not a production database.
- No dead-letter topic is configured; permanent failures block the partition.
- Direct Payment Service publication is not a transactional outbox and is not
  atomic with any future payment database write.
- Embedded Kafka tests use Spring Kafka's embedded broker; Docker/KRaft runtime
  must be verified separately when Docker is available.

