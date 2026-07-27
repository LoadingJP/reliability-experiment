# Fraud Slow Controlled Failure Investigation

## Summary

Original smoke run: `smoke-v1-20260727-085536`

Original failed scenario: `fraud-slow-controlled`

Current branch: `feature/smoke-failure-investigation`

Starting commit: `7ed94511a48a4e63aa52da8536ba9356c642fb1c`

Primary classification: `EXPERIMENT_RUNNER_DEFECT`

Recommendation: `PROCEED_TO_PILOT_WITH_DOCUMENTED_LIMITATION`

## Original Failure

The original smoke dataset is complete and internally consistent according to the validation report on `origin/feature/smoke-data-validation`. It contains 6 configured scenarios, 5 `PASSED`, 1 `FAILED`, and no skipped scenarios.

`fraud-slow-controlled` failed with:

```text
IllegalStateException - Ledger entry for evt-pay-07725558-482b-45e4-b3f2-c260e2c51ebb was not observed before timeout
```

The failed scenario configuration was:

| Field | Value |
|---|---|
| Fraud mode | `SLOW` |
| Payment resilience mode | `CONTROLLED` |
| Idempotency mode | `NONE` |
| Consumer mode | `IDEMPOTENT` |
| Consumer fault mode | `NORMAL` |
| Request count | `6` |
| Concurrency | `1` |
| Iterations | `1` |
| Warm-up count | `1` |
| Health timeout | `30000 ms` |
| Health poll | `500 ms` |
| Request timeout | `10000 ms` |
| Expected completion | Configure services, run warm-up, execute one measured batch, capture metrics, wait for Event Consumer ledger only when a successful payment event is expected, and preserve request-level failures in summaries. |

Original observed request outcomes:

| Metric | Value |
|---|---:|
| Measured requests | 6 |
| Successful request observations | 0 |
| Failed request observations | 6 |
| HTTP status codes | all `200` |
| Error type | all `CIRCUIT_OPEN` |
| Payment status | all `FAILED` |
| Final outcome | all `RESILIENCE_REJECTED` |
| Latency ms | 2427, 49, 22, 73, 17, 16 |
| Observed Fraud calls | 2 |
| Retry amplification factor | 0.3333333333333333 |
| Ledger entries | 0 |
| Duplicate ledger effects | 0 |
| Prevented duplicates | 0 |

Relevant original metric deltas:

| Metric | Before | After | Delta |
|---|---:|---:|---:|
| `fraud.requests.received` | 26 | 28 | 2 |
| `fraud.fault.delay.injected` | 17 | 19 | 2 |
| `payment.requests.total` | 24 | 30 | 6 |
| `payment.requests.success.total` | 23 | 23 | 0 |
| `payment.resilience.circuit_open.rejections.total` | unavailable | 6 | unavailable |
| `payment.records.created.total` | 24 | 30 | 6 |
| `payment.events.published.total` | 22 | 22 | 0 |
| `event.consumer.events.received.total` | 22 | 22 | 0 |
| `event.consumer.ledger.effects.created.total` | 22 | 22 | 0 |

Missing metric values were not inferred as zero.

## Root Cause

The controlled-resilience request outcomes were expected under injected slow Fraud pressure: the Payment Service opened/rejected through resilience controls and returned `FAILED` responses with `CIRCUIT_OPEN` and `RESILIENCE_REJECTED`.

The scenario was incorrectly marked failed because the Experiment Runner selected the first non-null `eventId` from all observations, including failed payment observations, and then waited for the Event Consumer ledger. Payment Service returns a `paymentId` in failed responses, so the runner derived an `evt-...` identifier even though Payment Service publishes events only for approved payments.

Payment Service behavior:

```text
PaymentProcessingService.publishIfApproved publishes only when response.paymentStatus() == PaymentStatus.APPROVED.
```

Runner defect:

```text
ExperimentRunner selected the first non-null eventId without checking RequestObservation.success().
```

Therefore, the primary defect was not Fraud `SLOW`, Payment `CONTROLLED`, Event Consumer processing, or the raw dataset. It was runner pass/fail classification and post-batch ledger waiting.

## Reproduction

Pre-fix targeted reproduction:

```powershell
java -jar experiment-runner\target\experiment-runner.jar --config experiment-runner\config\smoke-v1.yml --scenario fraud-slow-controlled --run-id investigation-fraud-slow-controlled-20260727-135320-prefix --output-dir results\investigation
```

Pre-fix outcome:

| Field | Value |
|---|---|
| Reproduced | yes |
| Scenario status | `FAILED` |
| Failure reason | `Ledger entry for evt-pay-7159709c-46dd-4a04-9380-6d9738d25a5d was not observed before timeout` |
| Requests | 6 |
| Request outcomes | 6 `CIRCUIT_OPEN`, 6 `FAILED`, 6 `RESILIENCE_REJECTED` |

Post-fix targeted rerun:

```powershell
java -jar experiment-runner\target\experiment-runner.jar --config experiment-runner\config\smoke-v1.yml --scenario fraud-slow-controlled --run-id investigation-fraud-slow-controlled-20260727-141225-postfix --output-dir results\investigation
```

Post-fix outcome:

| Field | Value |
|---|---|
| Scenario status | `PASSED` |
| Failure records | none |
| Requests | 6 |
| Successful request observations | 0 |
| Failed request observations | 6 |
| Request outcomes | 6 `CIRCUIT_OPEN`, 6 `FAILED`, 6 `RESILIENCE_REJECTED` |
| Observed Fraud calls | 2 |
| Ledger entries | 0 |

The request-level outcomes did not change; only the erroneous scenario-level ledger wait and failure classification was corrected.

## Fix

Files changed:

| File | Change |
|---|---|
| `experiment-runner/src/main/java/com/jhabindra/research/experimentrunner/core/ExperimentRunner.java` | Selects the Event Consumer ledger wait target from successful observations only. |
| `experiment-runner/src/test/java/com/jhabindra/research/experimentrunner/core/ExperimentRunnerTest.java` | Adds regression coverage for failed observations that contain event IDs. |

No raw smoke data was modified. No Fraud `SLOW` behavior, resilience behavior, request count, timeout, success criteria, or unrelated scenario was changed.

## Validation

Build and checks:

| Command | Result |
|---|---|
| `mvn -pl experiment-runner -am clean verify` | PASS, 27 tests across selected reactor, 0 failures |
| `mvn clean verify` | PASS, full reactor, normal opt-in Docker/Testcontainers test skipped |
| `git diff --check` | PASS |
| Conflict-marker scan with `git grep` | PASS, no matches |

Runtime validation:

| Command | Result |
|---|---|
| `docker compose down -v` | PASS |
| `docker compose up -d` | PASS |
| `docker compose ps` | Services healthy after startup |
| `.\scripts\verify-runtime.ps1` | Initial cold attempts exposed the already documented Kafka producer metadata warm-up limitation; warmed retry passed |
| Targeted fixed rerun | `fraud-slow-controlled` `PASSED` |

The Docker warm-up limitation is not the root cause of the smoke failure. It is retained as a pilot execution limitation: run and preserve runtime verification before pilot execution, and proceed only after a warmed verification pass.

## Pilot Recommendation

`PROCEED_TO_PILOT_WITH_DOCUMENTED_LIMITATION`

The runner defect has a verified fix and the targeted rerun passed. The documented limitation is the local Docker/Kafka cold-start producer metadata behavior observed during `verify-runtime.ps1`; pilot execution should start only after the runtime verifier passes on the warmed runtime.
