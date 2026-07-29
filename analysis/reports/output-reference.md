# Output Reference

## Tables

- `scenario_summary`: scenario-level status, configuration, success, latency,
  retry, Kafka, and skip fields.
- `latency_summary`: per-scenario latency distribution statistics.
- `retry_summary`: retry counts, fraud-call observations, and retry
  amplification.
- `failure_summary`: scenario failures, unsuccessful observations, HTTP error
  observations, failure records, and dominant error types.
- `idempotency_summary`: idempotency mode, key strategy, duplicate responses,
  conflicts, prevented duplicates, and distinct payment IDs.
- `kafka_delivery_summary`: event IDs, ledger entries, duplicate ledger effects,
  and delivery ratio when computable.
- `request_distribution`: per-scenario HTTP status and success distribution.
- `iteration_summary`: per-scenario, per-iteration request counts and latency
  statistics.

Each table is emitted as `.csv` and `.md`.

## Figures

- `latency_histogram.svg`
- `latency_boxplot.svg`
- `scenario_comparison.svg`
- `retry_amplification.svg`
- `failure_distribution.svg`
- `request_throughput.svg`
- `scenario_execution_timeline.svg`
- `iteration_comparison.svg`
