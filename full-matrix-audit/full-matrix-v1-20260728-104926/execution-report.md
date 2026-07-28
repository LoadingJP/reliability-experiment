# Full Matrix Execution Report

Run ID: full-matrix-v1-20260728-104926
Starting commit: 7d932044113170a6cc86ecbe507f2a2db2fe9956
Branch: feature/full-matrix-execution
Report timestamp: 2026-07-28T11:36:43.6683595-05:00

## Build And Runtime

Build result: PASS (mvn clean verify exit code 0; docker compose --progress plain build exit code 0)
Runtime verification: attempt 1 failed during payment-to-ledger warm-up; attempt 2 passed on warmed runtime.
Exact runner command: java -jar experiment-runner/target/experiment-runner.jar --config experiment-runner/config/full-matrix-v1.yml --run-id full-matrix-v1-20260728-104926 --output-dir results
Runner completion: all expected raw files were present, all configured scenarios were represented, and un-metadata.json contains completedAt.
Background process exit code: not captured because the process was polled after exit; completeness was verified from raw outputs and integrity checks.

## Matrix Coverage

Configured scenario count: 42
Configured iterations: 5
Scenario status counts:

``text
PASSED: 39
FAILED: 0
SKIPPED: 3
``

Request-row count: 13580

Skipped scenarios are documented in skipped-scenario-summary.md; each retained the external-restart orchestration reason.

## Paths

Raw result path: C:\Users\13462\EB2 NIW MICROSERVICES\reliability-full-matrix\results\full-matrix-v1-20260728-104926
External copied dataset path: C:\Users\13462\EB2 NIW MICROSERVICES\research-data\full-matrix-v1\full-matrix-v1-20260728-104926
Checksum manifest path: C:\Users\13462\EB2 NIW MICROSERVICES\research-data\full-matrix-v1\full-matrix-v1-20260728-104926.sha256
Audit path: C:\Users\13462\EB2 NIW MICROSERVICES\reliability-full-matrix\full-matrix-audit\full-matrix-v1-20260728-104926
External Docker log path: C:\Users\13462\EB2 NIW MICROSERVICES\research-data\full-matrix-v1\full-matrix-v1-20260728-104926-docker-compose-logs.txt

## Duration

Runner startedAt: 2026-07-28T16:06:07.464930200Z
Runner completedAt: 2026-07-28T16:29:21.131368100Z
Total run duration: 00:23:13.6664379
Duration seconds: 1393.666

## Docker Services And Image IDs

``text
CONTAINER                     REPOSITORY                            TAG                 IMAGE ID
reliability-event-consumer    reliability-runtime/event-consumer    local               d0910d19bef2
reliability-fraud-service     reliability-runtime/fraud-service     local               2655ddc5c3ac
reliability-kafka             confluentinc/cp-kafka                 7.6.1               620734d9fc0b
reliability-kafka-init        confluentinc/cp-kafka                 7.6.1               620734d9fc0b
reliability-payment-service   reliability-runtime/payment-service   local               cdaea247e260
``

Full pre-run and post-run Compose state is in docker-compose-ps-before.txt and docker-compose-ps-after.txt.

## Transient Failures

- Initial plain docker commands were unavailable on the PowerShell PATH; Docker commands were rerun with C:\Program Files\Docker\Docker\resources\bin prepended.
- The first runtime verification attempt accepted a payment but Event Consumer receive metrics did not increase within 60 polls. This was preserved in untime-verification-attempts.txt.
- The second runtime verification attempt passed on the warmed runtime.

## Defects And Data Integrity

Protocol or implementation defects discovered during this run: no new blocking defect was discovered and no implementation changes were made.
Textual "NaN" remained in raw Actuator metric snapshots only: metrics-before.json had 984 occurrences and metrics-after.json had 1008 occurrences. No textual "NaN" appeared in equests.*, scenario-summary.*, un-metadata.json, environment.json, or ailures.json.
Integrity checks: PASS. See integrity-checks.txt.

No scientific conclusions, statistical tests, or paper results are included in this audit.
