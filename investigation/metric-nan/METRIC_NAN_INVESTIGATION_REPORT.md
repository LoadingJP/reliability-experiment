# Metric NaN Investigation Report

## Scope

Repository: `C:\Users\13462\EB2 NIW MICROSERVICES\reliability-metric-nan`

Branch: `feature/metric-nan-investigation`

Starting commit: `1118d25` (`test: execute versioned pilot reliability experiment`)

Base/tracking branch at start: `origin/feature/pilot-execution`

Pilot dataset inspected read-only:
`C:\Users\13462\EB2 NIW MICROSERVICES\research-data\pilot-v1\pilot-v1-20260728-093751`

Runtime reproduction was not needed. Static evidence from the raw snapshots,
runner code, service code, Spring Boot Actuator/Micrometer/Kafka dependencies,
and a local Jackson serialization check identified the cause.

## Verification

- Current directory was the requested repository path.
- Initial branch/status: `feature/metric-nan-investigation...origin/feature/pilot-execution`; no local changes.
- Recent commits at start:
  - `1118d25 test: execute versioned pilot reliability experiment`
  - `3cd2a9a fix: correct controlled-fraud experiment execution`
  - `7ed9451 Merge branch 'feature/experiment-protocol' into feature/research-v1`
- Remote: `https://github.com/LoadingJP/reliability-experiment.git`
- Java: OpenJDK 21.0.1.
- Maven: Apache Maven 3.9.16.
- Dataset path existed and contained `metrics-before.json` and `metrics-after.json`.
- Pilot execution code, Actuator client, snapshot model, JSON/CSV writers,
  service metrics, Actuator configuration, data dictionary, protocol, and pilot
  audit were inspected.

## Inventory Summary

Total textual `"NaN"` values: `680`

| Source file | Count |
|---|---:|
| `metrics-before.json` | 328 |
| `metrics-after.json` | 352 |

| Service | Count |
|---|---:|
| `event-consumer` | 479 |
| `payment-service` | 201 |

Fraud Service had `0` textual `"NaN"` values.

| Snapshot type | Count |
|---|---:|
| BEFORE | 328 |
| AFTER | 352 |

| Statistic | Count |
|---|---:|
| VALUE | 680 |

| Metric kind | Count |
|---|---:|
| gauge | 680 |

Metric snapshots are scenario-batch snapshots. They do not contain an
`iteration` field, so `nan-inventory.csv` leaves `iteration` blank rather than
inventing per-iteration metric rows.

## Occurrences by Scenario

| Scenario | Count |
|---|---:|
| `baseline-normal` | 48 |
| `combined-controlled-atomic-idempotent` | 48 |
| `fraud-http-error-baseline` | 48 |
| `fraud-http-error-controlled` | 72 |
| `fraud-http-error-naive-retry` | 48 |
| `fraud-slow-baseline` | 48 |
| `fraud-timeout-controlled` | 96 |
| `idempotency-atomic-changed-payload` | 44 |
| `idempotency-atomic-concurrent` | 44 |
| `idempotency-non-atomic-concurrent` | 44 |
| `idempotency-none-concurrent` | 48 |
| `kafka-redelivery-idempotent` | 48 |
| `kafka-redelivery-non-idempotent` | 44 |

`idempotency-atomic-restart-replay` was skipped in the pilot and has no metric
snapshot rows.

## Unique Affected Metric Names

All 48 unique affected names are Kafka client metrics:

`kafka.consumer.coordinator.commit.latency.avg`,
`kafka.consumer.coordinator.commit.latency.max`,
`kafka.consumer.coordinator.join.time.avg`,
`kafka.consumer.coordinator.join.time.max`,
`kafka.consumer.coordinator.partition.assigned.latency.avg`,
`kafka.consumer.coordinator.partition.assigned.latency.max`,
`kafka.consumer.coordinator.partition.lost.latency.avg`,
`kafka.consumer.coordinator.partition.lost.latency.max`,
`kafka.consumer.coordinator.partition.revoked.latency.avg`,
`kafka.consumer.coordinator.partition.revoked.latency.max`,
`kafka.consumer.coordinator.rebalance.latency.avg`,
`kafka.consumer.coordinator.rebalance.latency.max`,
`kafka.consumer.coordinator.sync.time.avg`,
`kafka.consumer.coordinator.sync.time.max`,
`kafka.consumer.fetch.manager.fetch.size.avg`,
`kafka.consumer.fetch.manager.fetch.size.max`,
`kafka.consumer.fetch.manager.records.lag.avg`,
`kafka.consumer.fetch.manager.records.lag.max`,
`kafka.consumer.fetch.manager.records.lead.avg`,
`kafka.consumer.fetch.manager.records.lead.min`,
`kafka.consumer.fetch.manager.records.per.request.avg`,
`kafka.consumer.node.request.latency.avg`,
`kafka.consumer.node.request.latency.max`,
`kafka.consumer.node.request.size.avg`,
`kafka.consumer.node.request.size.max`,
`kafka.consumer.reauthentication.latency.avg`,
`kafka.consumer.reauthentication.latency.max`,
`kafka.producer.batch.size.avg`,
`kafka.producer.batch.size.max`,
`kafka.producer.compression.rate.avg`,
`kafka.producer.node.request.latency.avg`,
`kafka.producer.node.request.latency.max`,
`kafka.producer.node.request.size.avg`,
`kafka.producer.node.request.size.max`,
`kafka.producer.produce.throttle.time.avg`,
`kafka.producer.produce.throttle.time.max`,
`kafka.producer.reauthentication.latency.avg`,
`kafka.producer.reauthentication.latency.max`,
`kafka.producer.record.queue.time.avg`,
`kafka.producer.record.queue.time.max`,
`kafka.producer.record.size.avg`,
`kafka.producer.record.size.max`,
`kafka.producer.records.per.request.avg`,
`kafka.producer.request.latency.avg`,
`kafka.producer.request.latency.max`,
`kafka.producer.request.size.avg`,
`kafka.producer.request.size.max`,
`kafka.producer.topic.compression.rate`.

## Source Trace

The affected metrics are not custom service metrics from `PaymentMetrics`,
`EventConsumerMetrics`, or `FraudMetrics`.

The source chain is:

1. Payment Service uses Spring Kafka `KafkaTemplate`, which exposes Kafka
   producer client metrics.
2. Event Consumer uses Spring Kafka `@KafkaListener`, which exposes Kafka
   consumer client metrics.
3. Spring Boot 3.3.13, Micrometer 1.13.15, Spring Kafka 3.2.10, and Kafka
   clients 3.7.2 are present in the affected services.
4. Micrometer `KafkaMetrics` binds numeric Kafka metrics as gauges unless they
   are Kafka cumulative counters.
5. Kafka clients `Avg`, `Max`, and `Min` sampled-stat implementations return
   `Double.NaN` when the sample event count is zero.
6. Spring Boot Actuator `MetricsEndpoint` reads Micrometer
   `Measurement.getValue()` as a `double` and exposes it as a metric
   measurement.
7. Jackson serializes `Double.NaN` as textual JSON `"NaN"` and rejects a bare
   `NaN` token by default.
8. `ActuatorClient.metrics()` reads `/actuator/metrics/{name}` into a raw
   Jackson `JsonNode`.
9. `MetricSnapshot` stores service metric maps as `Map<String, JsonNode>`.
10. `ResultWriter` writes the snapshots with Jackson, preserving the raw
    Actuator metric payload semantics.

Therefore the raw snapshot values are Actuator/Micrometer/Kafka source values,
serialized textually by Jackson. They are not produced by the runner snapshot
model or JSON writer fabricating values.

## Source Representation

In the pilot snapshot files, every affected value is:

- JSON string: `"NaN"`.
- Not a finite JSON number.
- Not `null`.
- Not missing.
- Not a bare non-standard `NaN` token.
- Not positive or negative infinity.

The local Jackson check showed:

- `Double.NaN` serializes as `{"value":"NaN"}`.
- `Double.POSITIVE_INFINITY` serializes as `{"value":"Infinity"}`.
- Bare `{"value":NaN}` fails parsing with `JsonParseException`.

That rules out successful runner parsing of a bare `NaN` Actuator response with
the current mapper.

## Classification

All affected metrics are classified as `EMPTY_DISTRIBUTION_STATISTIC`.

Rationale: the affected values are Kafka client sampled average, maximum,
minimum, latency, size, compression, or ratio gauges whose backing Kafka
sampled statistic had no observations in the active sample window. Kafka
represents that undefined sampled statistic as `Double.NaN`; Actuator/Jackson
then serializes it as textual `"NaN"`.

This is not a valid zero-count counter. No affected metric is one of the V1
custom counters used for scenario summaries.

## Runner Defect Found and Fixed

The raw textual `"NaN"` values are source values from Actuator/Kafka, but a
separate runner parsing defect existed in derived summary arithmetic:
`MetricValues.value(...)` used `JsonNode.asDouble()`. For textual `"NaN"` this
can produce a non-finite Java double, and `Math.round(Double.NaN)` returns `0`.

That behavior violates the data dictionary rule that missing/undefined metrics
must not become zero. The fix changes `MetricValues` to accept only finite JSON
number nodes and return `null` for textual values, numeric NaN, and infinities.
Derived summaries now preserve unavailable metric deltas as `null` or use the
existing request-observation fallback where applicable.

Raw metric snapshots remain unchanged and continue to preserve Actuator payloads.

## Research Impact

Impact classification: `NO_IMPACT_ON_REQUIRED_FIELDS`.

Evidence:

- No affected metric name overlaps with the V1 required summary inputs:
  `fraud.requests.received`,
  `event.consumer.ledger.effects.created.total`,
  `event.consumer.ledger.effects.duplicate.total`,
  `payment.idempotency.prevented.duplicate.executions.total`, or
  `event.consumer.ledger.effects.prevented.total`.
- No affected metric is a latency field used by `scenario-summary.*`; summary
  latency fields are derived from `requests.*` client observations.
- Retry amplification in `scenario-summary.*` uses observed Fraud call counts
  and request totals, not Kafka producer/consumer client gauges.
- Duplicate responses, conflicts, distinct payment IDs, and request counts are
  derived from request observations.
- Ledger and prevented-duplicate fields use custom Event Consumer and Payment
  counters, not Kafka internal gauges.
- Circuit-breaker metrics are Payment Service gauges and are not in the NaN
  inventory.
- Consumer redelivery protocol metrics are custom Event Consumer counters and
  are not in the NaN inventory.

See `impact-assessment.md` for the field-by-field assessment.

## Tests and Validation

Focused regression tests run:

`mvn -pl experiment-runner -am '-Dtest=MetricValuesTest,SummaryAndHealthTest' '-Dsurefire.failIfNoSpecifiedTests=false' test`

Result: PASS, 11 tests.

The added tests cover:

- finite metric values and deltas;
- missing/errored metrics;
- valid zero-count metrics;
- textual `NaN` and infinities;
- numeric `NaN` and infinities;
- fallback behavior for Fraud call summaries;
- null preservation in summary JSON output;
- no conversion of unavailable metrics to zero.

Required validation after code changes:

- `mvn -pl experiment-runner -am clean verify`: PASS; runner reactor built and
  34 tests ran with 0 failures/errors/skips.
- `mvn clean verify`: PASS; full reactor built and 112 tests ran with 0
  failures/errors and 1 Docker-dependent Testcontainers test skipped because no
  valid Docker environment was available.
- `git diff --check`: PASS; only Git line-ending warnings for touched Java
  files.
- `git grep -n -e '<<<<<<<' -e '=======' -e '>>>>>>>' -- .`: PASS; no merge
  conflict markers found.

## Files Produced

- `nan-inventory.csv`: complete 680-row inventory.
- `affected-metrics.csv`: grouped affected metric/service rows.
- `source-trace.csv`: source-chain classification for each affected metric.
- `impact-assessment.md`: required-field impact assessment.
- `checksums.sha256`: checksums for investigation artifacts.

No `raw-actuator-examples.json` was produced because no runtime reproduction was
performed. No `reproduction-command.txt` was produced for the same reason.

## Backward Compatibility

Raw metric snapshot schema is unchanged. Existing finite metric deltas are
unchanged. The only derived-output behavior change is for nonnumeric or
non-finite metric values used in summary calculations: they now become missing
(`null` in JSON, blank in CSV) instead of potentially becoming zero through
rounding.

## Future Representation Policy

Raw Actuator snapshots should continue preserving the source payload. Any
future normalized metric extract should represent:

- finite numeric values as numbers;
- unavailable or undefined sampled statistics as `null`;
- the availability reason or source representation where practical;
- no fabricated zero replacement.

## Recommendation

`PROCEED_AFTER_FIX_MERGED`

The pilot raw `"NaN"` strings are explained and do not affect required V1 fields,
but the focused runner parsing fix should be merged before full-matrix execution
so future derived summaries cannot convert undefined metric inputs into zero.
