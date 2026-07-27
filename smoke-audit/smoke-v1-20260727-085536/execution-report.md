# Smoke Experiment Execution Report

Run ID: smoke-v1-20260727-085536
Starting commit: 7ed94511a48a4e63aa52da8536ba9356c642fb1c
Branch: feature/smoke-execution
Raw result directory: C:\Users\13462\EB2 NIW MICROSERVICES\reliability-smoke\results\smoke-v1-20260727-085536
Audit directory: C:\Users\13462\EB2 NIW MICROSERVICES\reliability-smoke\smoke-audit\smoke-v1-20260727-085536

## Command

```powershell
java -jar experiment-runner/target/experiment-runner.jar --config experiment-runner/config/smoke-v1.yml --run-id smoke-v1-20260727-085536 --output-dir results
```

## Pre-Run Verification

- Initial repository state was clean on feature/smoke-execution before raw/audit files were generated.
- mvn clean verify completed successfully.
- Docker Desktop was running. Docker CLI was installed but not initially on this PowerShell PATH; Docker commands were run after prepending C:\Program Files\Docker\Docker\resources\bin to PATH.
- First verify-runtime.ps1 attempt failed while waiting for event.consumer.events.received.total to increase after the accepted smoke payment.
- Warmed verify-runtime.ps1 retry completed successfully; Kafka topic payment-events, service health, event receipt, and ledger effect were verified.

## Environment

- Java: OpenJDK 21.0.1.
- Maven: Apache Maven 3.9.16.
- Docker: Docker 29.2.0; Docker Compose v5.0.2.
- Host OS: Microsoft Windows 11 Home 10.0.26200, 64-bit.
- Host CPU count: 8 logical processors.
- Host memory captured: 8,490,553,344 bytes physical; Docker Desktop memory reported 4,056,117,248 bytes.
- Active/local Docker images and service container IDs are recorded in environment-capture.txt.

## Docker Services Used

- kafka / reliability-kafka / confluentinc/cp-kafka:7.6.1.
- kafka-init / reliability-kafka-init / confluentinc/cp-kafka:7.6.1.
- fraud-service / reliability-fraud-service / reliability-runtime/fraud-service:local.
- payment-service / reliability-payment-service / reliability-runtime/payment-service:local.
- event-consumer / reliability-event-consumer / reliability-runtime/event-consumer:local.

## Scenario Configuration And Status

| Scenario | Family | Fraud | Resilience | Idempotency | Consumer | Consumer Fault | Requests | Concurrency | Status |
|---|---|---|---|---|---|---|---:|---:|---|
| baseline-normal | BASELINE | NORMAL | BASELINE | NONE | IDEMPOTENT | NORMAL | 6 | 1 | PASSED |
| fraud-slow-baseline | FRAUD_FAULT | SLOW | BASELINE | NONE | IDEMPOTENT | NORMAL | 6 | 1 | PASSED |
| fraud-slow-naive-retry | RETRY_AMPLIFICATION | SLOW | NAIVE_RETRY | NONE | IDEMPOTENT | NORMAL | 6 | 1 | PASSED |
| fraud-slow-controlled | RETRY_AMPLIFICATION | SLOW | CONTROLLED | NONE | IDEMPOTENT | NORMAL | 6 | 1 | FAILED |
| idempotency-atomic-concurrent | HTTP_IDEMPOTENCY | NORMAL | BASELINE | ATOMIC | IDEMPOTENT | NORMAL | 6 | 6 | PASSED |
| kafka-redelivery-idempotent | KAFKA_REDELIVERY | NORMAL | BASELINE | NONE | IDEMPOTENT | FAIL_AFTER_LEDGER_WRITE_BEFORE_OFFSET_COMMIT | 1 | 1 | PASSED |

## Raw Output Files

- environment.json (476 bytes)
- failures.json (375 bytes)
- metrics-after.json (1579925 bytes)
- metrics-before.json (1579226 bytes)
- requests.csv (10636 bytes)
- requests.json (51117 bytes)
- run-metadata.json (5078 bytes)
- scenario-summary.csv (1148 bytes)
- scenario-summary.json (3968 bytes)

## Counts

- PASSED scenarios: 5
- FAILED scenarios: 1
- SKIPPED scenarios: 0
- Request rows: 31

## Basic Execution Checks

- run_id=smoke-v1-20260727-085536
- raw_dir=C:\Users\13462\EB2 NIW MICROSERVICES\reliability-smoke\results\smoke-v1-20260727-085536
- required_files_present=True
- required_files_nonempty=True
- run_id_consistent=True
- scenario_ids_present=True
- scenario_ids=baseline-normal,fraud-slow-baseline,fraud-slow-naive-retry,fraud-slow-controlled,idempotency-atomic-concurrent,kafka-redelivery-idempotent
- run_end_not_before_start=True
- request_timestamps_present_and_ordered=True
- http_status_populated=True
- skipped_count=0
- skipped_have_reasons=True
- failed_count=1
- failures_have_error_info=True
- requests_csv_rows=31
- requests_json_rows=31
- summary_total_requests=31
- raw_request_count_matches=True
- placeholder_matches=0

## Failures Preserved

- fraud-slow-controlled phase scenario: IllegalStateException - Ledger entry for evt-pay-07725558-482b-45e4-b3f2-c260e2c51ebb was not observed before timeout

## Transient / Operational Notes

- Maven verification logged Testcontainers Docker-environment warnings and skipped the opt-in KafkaDockerIntegrationTest; the Maven reactor still finished successfully.
- Initial runtime verification payment publication logged Topic payment-events not present in metadata after 1000 ms; the warmed retry passed.
- Event Consumer logs include Kafka coordinator warm-up messages such as NOT_COORDINATOR and coordinator unavailable before the consumer group stabilized.
- Runner process exited 0 while recording one scenario as FAILED; the failed scenario record remains in scenario-summary.* and failures.json.
- kafka-init container ID is unavailable in this audit because the init container ID was not captured before docker compose down removed it.

## Checksums

SHA-256 checksums for raw result files are in C:\Users\13462\EB2 NIW MICROSERVICES\reliability-smoke\smoke-audit\smoke-v1-20260727-085536\file-checksums.sha256.

## Raw Data Policy

Raw result files under results/ were not manually edited. Generated raw results are ignored by repository policy; git check-ignore output is recorded in git-state.txt.
