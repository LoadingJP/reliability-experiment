# Findings Summary

- Dataset scope: 42 configured scenarios, 13580 request rows, 3 skipped restart-replay scenarios.
- Request outcomes: 6931 request observations were classified unsuccessful, while scenario-level FAILED count was 0.
- Retry amplification: observed HTTP error amplification was 3 for naive retry versus 1 for baseline in the same fault family.
- HTTP idempotency: atomic concurrent duplicate handling recorded 295 prevented duplicates; non-atomic concurrent handling recorded 0 prevented duplicates.
- Kafka redelivery: non-idempotent post-ledger redelivery recorded 8 duplicate ledger effects; idempotent post-ledger redelivery recorded 0.
- Latency range: observed mean latency ranged from 20.778 ms in fraud-timeout-coordinated to 4036.4 ms in fraud-slow-baseline.
- Inference policy: no statistical-significance claims are made; effect sizes and iteration-level bootstrap intervals are descriptive.
