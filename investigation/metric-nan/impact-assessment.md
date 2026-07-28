# Metric NaN Impact Assessment

Impact classification: `NO_IMPACT_ON_REQUIRED_FIELDS`

## Basis

The NaN inventory contains 680 textual `"NaN"` values across 48 unique metric
names. Every affected metric is an internal Kafka client gauge under
`kafka.consumer.*` or `kafka.producer.*`.

No affected metric is one of the custom Fraud Service, Payment Service, or Event
Consumer metrics used by the V1 protocol summaries.

## Required Field Review

| Protocol variable | Required source | Affected by NaN inventory | Evidence |
|---|---|---:|---|
| Observed Fraud calls | `fraud.requests.received` delta, with request-row fallback | No | Affected metric names contain no `fraud.*` metrics. |
| Retry counts | Request observations and response fields | No | NaN inventory is metric snapshots only and contains only Kafka gauges. |
| Amplification factor inputs | Observed Fraud calls and request totals | No | Neither input is a Kafka client gauge. |
| Circuit-breaker metrics | `payment.circuitbreaker.*` gauges | No | No `payment.circuitbreaker.*` metric appears in `affected-metrics.csv`. |
| Latency | Request-row latency fields; optional service timers | No | Summary latency is from `requests.*`; affected names are Kafka internal gauges, not `payment.latency`, `payment.fraud.client.latency`, `fraud.processing.latency`, or `event.consumer.processing.latency`. |
| Duplicate payment counts | Request observations and Payment custom counters | No | No `payment.idempotency.*` duplicate metric appears in the NaN inventory. |
| Ledger counts | `event.consumer.ledger.effects.created.total` | No | The required ledger counter is finite/not affected. |
| Redelivery counts | `event.consumer.events.redeliveries.total` | No | The redelivery counter is finite/not affected. |
| Prevented duplicates | `payment.idempotency.prevented.duplicate.executions.total` plus `event.consumer.ledger.effects.prevented.total` | No | Neither required counter appears in the NaN inventory. |

## Existing Pilot Summary Fields

The affected metrics do not explain or alter the values in
`scenario-summary.csv` or `scenario-summary.json`. Those files derive required
fields from request observations and custom counter deltas. The skipped
`idempotency-atomic-restart-replay` scenario remains a protocol skip and is not
caused by metric NaN values.

## Residual Risk

Before this investigation, `MetricValues.value(...)` could treat textual or
numeric non-finite metric values as arithmetic inputs. If a future required
metric ever surfaced as textual `"NaN"` or numeric NaN/infinity, a derived delta
could incorrectly round to zero. The code fix added in this investigation
removes that risk by returning `null` for nonnumeric and non-finite values.

## Conclusion

The pilot NaN values are optional Kafka client observability metrics and do not
materially affect required protocol variables. The full matrix should proceed
only after the runner parsing fix is merged.
