# Failure Summary

Scenario status counts:
PASSED: 39
SKIPPED: 3

Failed scenarios:
``text
No FAILED scenarios in scenario-summary.csv.
``

Failed request rows: 6931
Failed request rows without error_type and error_message: 0

Failures.json records:
``json
[ {
  "runId" : "full-matrix-v1-20260728-104926",
  "scenarioId" : "idempotency-none-restart-replay",
  "iteration" : null,
  "requestIndex" : null,
  "phase" : "precondition",
  "errorType" : "SKIPPED",
  "errorMessage" : "Scenario requires external process restart orchestration; no restart command is configured.",
  "timestamp" : "2026-07-28T16:27:46.906219Z"
}, {
  "runId" : "full-matrix-v1-20260728-104926",
  "scenarioId" : "idempotency-non-atomic-restart-replay",
  "iteration" : null,
  "requestIndex" : null,
  "phase" : "precondition",
  "errorType" : "SKIPPED",
  "errorMessage" : "Scenario requires external process restart orchestration; no restart command is configured.",
  "timestamp" : "2026-07-28T16:27:49.474591500Z"
}, {
  "runId" : "full-matrix-v1-20260728-104926",
  "scenarioId" : "idempotency-atomic-restart-replay",
  "iteration" : null,
  "requestIndex" : null,
  "phase" : "precondition",
  "errorType" : "SKIPPED",
  "errorMessage" : "Scenario requires external process restart orchestration; no restart command is configured.",
  "timestamp" : "2026-07-28T16:27:52.171790500Z"
} ]
``
