| scenario_id | scenario_status | failed_requests | unsuccessful_observations | http_error_observations | conflicts | failure_records | dominant_error_type | skip_reason |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| baseline-normal | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| combined-controlled-atomic-idempotent | PASSED | 300 | 300 | 35 | 35 | 0 | CIRCUIT_OPEN |  |
| combined-timeout-controlled-atomic-idempotent | PASSED | 300 | 300 | 58 | 58 | 0 | CIRCUIT_OPEN |  |
| fraud-http-error-baseline | PASSED | 500 | 500 | 0 | 0 | 0 | DOWNSTREAM_HTTP_5XX |  |
| fraud-http-error-controlled | PASSED | 500 | 500 | 0 | 0 | 0 | CIRCUIT_OPEN |  |
| fraud-http-error-coordinated | PASSED | 500 | 500 | 0 | 0 | 0 | CIRCUIT_OPEN |  |
| fraud-http-error-naive-retry | PASSED | 500 | 500 | 0 | 0 | 0 | DOWNSTREAM_HTTP_5XX |  |
| fraud-intermittent-baseline | PASSED | 168 | 168 | 0 | 0 | 0 | DOWNSTREAM_HTTP_5XX |  |
| fraud-intermittent-controlled | PASSED | 493 | 493 | 0 | 0 | 0 | CIRCUIT_OPEN |  |
| fraud-intermittent-coordinated | PASSED | 499 | 499 | 0 | 0 | 0 | CIRCUIT_OPEN |  |
| fraud-intermittent-naive-retry | PASSED | 168 | 168 | 0 | 0 | 0 | DOWNSTREAM_HTTP_5XX |  |
| fraud-slow-baseline | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| fraud-slow-controlled | PASSED | 500 | 500 | 0 | 0 | 0 | CIRCUIT_OPEN |  |
| fraud-slow-coordinated | PASSED | 500 | 500 | 0 | 0 | 0 | CIRCUIT_OPEN |  |
| fraud-slow-naive-retry | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| fraud-timeout-baseline | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| fraud-timeout-controlled | PASSED | 500 | 500 | 0 | 0 | 0 | CIRCUIT_OPEN |  |
| fraud-timeout-coordinated | PASSED | 500 | 500 | 0 | 0 | 0 | CIRCUIT_OPEN |  |
| fraud-timeout-naive-retry | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| fraud-variable-latency-baseline | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| fraud-variable-latency-controlled | PASSED | 493 | 493 | 0 | 0 | 0 | CIRCUIT_OPEN |  |
| fraud-variable-latency-coordinated | PASSED | 500 | 500 | 0 | 0 | 0 | CIRCUIT_OPEN |  |
| fraud-variable-latency-naive-retry | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| idempotency-atomic-changed-payload | PASSED | 5 | 5 | 5 | 5 | 0 | HTTP_409 |  |
| idempotency-atomic-concurrent | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| idempotency-atomic-restart-replay | SKIPPED | 0 | 0 | 0 | 0 | 1 | SKIPPED | Scenario requires external process restart orchestration; no restart command is configured. |
| idempotency-atomic-sequential | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| idempotency-non-atomic-changed-payload | PASSED | 5 | 5 | 5 | 5 | 0 | HTTP_409 |  |
| idempotency-non-atomic-concurrent | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| idempotency-non-atomic-restart-replay | SKIPPED | 0 | 0 | 0 | 0 | 1 | SKIPPED | Scenario requires external process restart orchestration; no restart command is configured. |
| idempotency-non-atomic-sequential | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| idempotency-none-changed-payload | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| idempotency-none-concurrent | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| idempotency-none-restart-replay | SKIPPED | 0 | 0 | 0 | 0 | 1 | SKIPPED | Scenario requires external process restart orchestration; no restart command is configured. |
| idempotency-none-sequential | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| kafka-intermittent-redelivery-idempotent | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| kafka-intermittent-redelivery-non-idempotent | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| kafka-redelivery-idempotent | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| kafka-redelivery-non-idempotent | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| normal-controlled | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| normal-coordinated | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
| normal-naive-retry | PASSED | 0 | 0 | 0 | 0 | 0 |  |  |
