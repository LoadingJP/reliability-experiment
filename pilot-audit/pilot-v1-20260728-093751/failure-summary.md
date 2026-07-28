# Failure Summary

Scenario status counts:
PASSED: 13
SKIPPED: 1

Failed scenarios:
``text
No FAILED scenarios in scenario-summary.csv.
``

Skipped scenarios:
``text
"scenario_id","scenario_status","skip_reason"
"idempotency-atomic-restart-replay","SKIPPED","Scenario requires external process restart orchestration; no restart command is configured."
``

Runtime verification transient failures:
- Attempt 1 timed out calling Event Consumer /admin/status after health and admin checks had passed.
- Attempt 2 hit the documented Kafka cold-start producer metadata timeout: Topic payment-events not present in metadata after 1000 ms.
- Attempt 3 passed on warmed runtime.

Integrity issue:
- Raw metric snapshots contain textual NaN values: metrics-before.json=328, metrics-after.json=352. Raw files were not edited.

Pilot runner exit code: 0.
