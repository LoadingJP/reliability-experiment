| scenario_id | family | comparison_group | scenario_status | total_requests | success_rate | mean_latency_ms | p95_latency_ms | retry_amplification_factor | ledger_entries | duplicate_responses | conflicts | skip_reason |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| baseline-normal | BASELINE | healthy-resilience-overhead | PASSED | 500 | 1 | 370.102 | 611.05 | 1 | 391 | 0 | 0 |  |
| combined-controlled-atomic-idempotent | COMBINED | combined-slow-controlled-atomic-consumer | PASSED | 300 | 0 | 862.147 | 2024.05 | 0.013 | 0 | 0 | 35 |  |
| combined-timeout-controlled-atomic-idempotent | COMBINED | combined-timeout-controlled-atomic-consumer | PASSED | 300 | 0 | 785.827 | 2021 | 0.013 | 0 | 0 | 58 |  |
| fraud-http-error-baseline | FRAUD_FAULT | fraud-http-error-resilience | PASSED | 500 | 0 | 106.752 | 178.1 | 1 | 0 | 0 | 0 |  |
| fraud-http-error-controlled | RETRY_AMPLIFICATION | fraud-http-error-resilience | PASSED | 500 | 0 | 40.218 | 90 | 0.004 | 0 | 0 | 0 |  |
| fraud-http-error-coordinated | RETRY_AMPLIFICATION | fraud-http-error-resilience | PASSED | 500 | 0 | 36.476 | 83.05 | 0 | 0 | 0 | 0 |  |
| fraud-http-error-naive-retry | RETRY_AMPLIFICATION | fraud-http-error-resilience | PASSED | 500 | 0 | 389.762 | 440.15 | 3 | 0 | 0 | 0 |  |
| fraud-intermittent-baseline | FRAUD_FAULT | fraud-intermittent-resilience | PASSED | 500 | 0.664 | 105.846 | 177.05 | 1 | 332 | 0 | 0 |  |
| fraud-intermittent-controlled | RETRY_AMPLIFICATION | fraud-intermittent-resilience | PASSED | 500 | 0.014 | 42.606 | 91.05 | 0.02 | 7 | 0 | 0 |  |
| fraud-intermittent-coordinated | RETRY_AMPLIFICATION | fraud-intermittent-resilience | PASSED | 500 | 0.002 | 40.36 | 93.05 | 0.004 | 1 | 0 | 0 |  |
| fraud-intermittent-naive-retry | RETRY_AMPLIFICATION | fraud-intermittent-resilience | PASSED | 500 | 0.664 | 190.706 | 444 | 1.672 | 332 | 0 | 0 |  |
| fraud-slow-baseline | FRAUD_FAULT | fraud-slow-resilience | PASSED | 500 | 1 | 4036.4 | 4098 | 1 | 500 | 0 | 0 |  |
| fraud-slow-controlled | RETRY_AMPLIFICATION | fraud-slow-resilience | PASSED | 500 | 0 | 70.724 | 107 | 0.004 | 0 | 0 | 0 |  |
| fraud-slow-coordinated | RETRY_AMPLIFICATION | fraud-slow-resilience | PASSED | 500 | 0 | 52.768 | 98 | 0.004 | 0 | 0 | 0 |  |
| fraud-slow-naive-retry | RETRY_AMPLIFICATION | fraud-slow-resilience | PASSED | 500 | 1 | 4030.038 | 4082.05 | 1 | 500 | 0 | 0 |  |
| fraud-timeout-baseline | FRAUD_FAULT | fraud-timeout-resilience | PASSED | 500 | 1 | 3017.534 | 3042 | 1 | 500 | 0 | 0 |  |
| fraud-timeout-controlled | RETRY_AMPLIFICATION | fraud-timeout-resilience | PASSED | 500 | 0 | 32.112 | 79 | 0 | 0 | 0 | 0 |  |
| fraud-timeout-coordinated | RETRY_AMPLIFICATION | fraud-timeout-resilience | PASSED | 500 | 0 | 20.778 | 68.1 | 0 | 0 | 0 | 0 |  |
| fraud-timeout-naive-retry | RETRY_AMPLIFICATION | fraud-timeout-resilience | PASSED | 500 | 1 | 3019.498 | 3046.1 | 1 | 500 | 0 | 0 |  |
| fraud-variable-latency-baseline | FRAUD_FAULT | fraud-variable-latency-resilience | PASSED | 500 | 1 | 1061.144 | 1904 | 1 | 500 | 0 | 0 |  |
| fraud-variable-latency-controlled | RETRY_AMPLIFICATION | fraud-variable-latency-resilience | PASSED | 500 | 0.014 | 69.864 | 104 | 0.032 | 7 | 0 | 0 |  |
| fraud-variable-latency-coordinated | RETRY_AMPLIFICATION | fraud-variable-latency-resilience | PASSED | 500 | 0 | 40.46 | 91.05 | 0 | 0 | 0 | 0 |  |
| fraud-variable-latency-naive-retry | RETRY_AMPLIFICATION | fraud-variable-latency-resilience | PASSED | 500 | 1 | 1027.89 | 1899.15 | 1 | 500 | 0 | 0 |  |
| idempotency-atomic-changed-payload | HTTP_IDEMPOTENCY | http-idempotency-payload-conflict | PASSED | 10 | 0.5 | 49.9 | 97.4 | 0.5 | 5 | 0 | 5 |  |
| idempotency-atomic-concurrent | HTTP_IDEMPOTENCY | http-idempotency-concurrency | PASSED | 300 | 1 | 382.743 | 700.15 | 0.017 | 5 | 295 | 0 |  |
| idempotency-atomic-restart-replay | HTTP_IDEMPOTENCY_RESTART_REPLAY | http-idempotency-restart-replay | SKIPPED | 0 | 0 | 0 | 0 |  |  | 0 | 0 | Scenario requires external process restart orchestration; no restart command is configured. |
| idempotency-atomic-sequential | HTTP_IDEMPOTENCY | http-idempotency-sequential | PASSED | 10 | 1 | 55.1 | 108.2 | 0.5 | 5 | 5 | 0 |  |
| idempotency-non-atomic-changed-payload | HTTP_IDEMPOTENCY | http-idempotency-payload-conflict | PASSED | 10 | 0.5 | 63.5 | 190.95 | 0.5 | 5 | 0 | 5 |  |
| idempotency-non-atomic-concurrent | HTTP_IDEMPOTENCY | http-idempotency-concurrency | PASSED | 300 | 1 | 280.537 | 574.7 | 0.127 | 38 | 262 | 0 |  |
| idempotency-non-atomic-restart-replay | HTTP_IDEMPOTENCY_RESTART_REPLAY | http-idempotency-restart-replay | SKIPPED | 0 | 0 | 0 | 0 |  |  | 0 | 0 | Scenario requires external process restart orchestration; no restart command is configured. |
| idempotency-non-atomic-sequential | HTTP_IDEMPOTENCY | http-idempotency-sequential | PASSED | 10 | 1 | 48.9 | 89.35 | 0.5 | 5 | 5 | 0 |  |
| idempotency-none-changed-payload | HTTP_IDEMPOTENCY | http-idempotency-payload-conflict | PASSED | 10 | 1 | 59.1 | 60.55 | 1 | 10 | 0 | 0 |  |
| idempotency-none-concurrent | HTTP_IDEMPOTENCY | http-idempotency-concurrency | PASSED | 300 | 1 | 211.837 | 379.15 | 1 | 300 | 0 | 0 |  |
| idempotency-none-restart-replay | HTTP_IDEMPOTENCY_RESTART_REPLAY | http-idempotency-restart-replay | SKIPPED | 0 | 0 | 0 | 0 |  |  | 0 | 0 | Scenario requires external process restart orchestration; no restart command is configured. |
| idempotency-none-sequential | HTTP_IDEMPOTENCY | http-idempotency-sequential | PASSED | 10 | 1 | 65.4 | 96.45 | 1 | 10 | 0 | 0 |  |
| kafka-intermittent-redelivery-idempotent | KAFKA_REDELIVERY | kafka-intermittent-redelivery | PASSED | 5 | 1 | 59 | 59.8 | 1 | 9 | 0 | 0 |  |
| kafka-intermittent-redelivery-non-idempotent | KAFKA_REDELIVERY | kafka-intermittent-redelivery | PASSED | 5 | 1 | 58.8 | 61.4 | 1 | 6 | 0 | 0 |  |
| kafka-redelivery-idempotent | KAFKA_REDELIVERY | kafka-post-ledger-redelivery | PASSED | 5 | 1 | 73 | 88.4 | 1 | 8 | 0 | 0 |  |
| kafka-redelivery-non-idempotent | KAFKA_REDELIVERY | kafka-post-ledger-redelivery | PASSED | 5 | 1 | 60.2 | 61.8 | 1 | 15 | 0 | 0 |  |
| normal-controlled | BASELINE | healthy-resilience-overhead | PASSED | 500 | 1 | 213.44 | 319.25 | 1 | 500 | 0 | 0 |  |
| normal-coordinated | BASELINE | healthy-resilience-overhead | PASSED | 500 | 1 | 254.02 | 448.7 | 1 | 469 | 0 | 0 |  |
| normal-naive-retry | BASELINE | healthy-resilience-overhead | PASSED | 500 | 1 | 306.174 | 504.2 | 1 | 500 | 0 | 0 |  |
