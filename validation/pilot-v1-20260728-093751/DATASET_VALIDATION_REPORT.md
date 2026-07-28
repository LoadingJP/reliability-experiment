# Pilot Dataset Validation Report

Run ID: pilot-v1-20260728-093751
Dataset path: C:\Users\13462\EB2 NIW MICROSERVICES\research-data\pilot-v1\pilot-v1-20260728-093751
Protocol config: C:\Users\13462\EB2 NIW MICROSERVICES\reliability-pilot-validation\experiment-runner\config\pilot-v1.yml
Recommendation: ACCEPT_WITH_WARNINGS

## Validation Summary

- Checksum result: PASSED
- Files validated: 9
- Request count: 912
- Scenario count: 14 of 14 configured
- Iteration coverage: 3
- JSON validation: PASSED
- CSV validation: PASSED
- Identifier integrity: PASSED
- Temporal integrity: PASSED
- Cross-file consistency: PASSED
- Summary recalculation: PASSED
- Protocol compliance: PASSED
- Null values inventoried: 4008
- Missing fields inventoried: 0
- Textual NaN count: 680
- Textual NaN affected metrics: kafka.producer.node.request.latency.avg, kafka.producer.node.request.latency.max, kafka.producer.node.request.size.avg, kafka.producer.node.request.size.max, kafka.producer.reauthentication.latency.avg, kafka.producer.reauthentication.latency.max, kafka.consumer.coordinator.join.time.avg, kafka.consumer.coordinator.join.time.max, kafka.consumer.coordinator.partition.assigned.latency.avg, kafka.consumer.coordinator.partition.assigned.latency.max, kafka.consumer.coordinator.partition.lost.latency.avg, kafka.consumer.coordinator.partition.lost.latency.max, kafka.consumer.coordinator.partition.revoked.latency.avg, kafka.consumer.coordinator.partition.revoked.latency.max, kafka.consumer.coordinator.rebalance.latency.avg, kafka.consumer.coordinator.rebalance.latency.max, kafka.consumer.coordinator.sync.time.avg, kafka.consumer.coordinator.sync.time.max, kafka.consumer.node.request.latency.avg, kafka.consumer.node.request.latency.max, kafka.consumer.node.request.size.avg, kafka.consumer.node.request.size.max, kafka.consumer.reauthentication.latency.avg, kafka.consumer.reauthentication.latency.max, kafka.producer.batch.size.avg, kafka.producer.batch.size.max, kafka.producer.compression.rate.avg, kafka.producer.produce.throttle.time.avg, kafka.producer.produce.throttle.time.max, kafka.producer.record.queue.time.avg, kafka.producer.record.queue.time.max, kafka.producer.record.size.avg, kafka.producer.record.size.max, kafka.producer.records.per.request.avg, kafka.producer.request.latency.avg, kafka.producer.request.latency.max, kafka.producer.request.size.avg, kafka.producer.request.size.max, kafka.producer.topic.compression.rate, kafka.consumer.coordinator.commit.latency.avg, kafka.consumer.coordinator.commit.latency.max, kafka.consumer.fetch.manager.fetch.size.avg, kafka.consumer.fetch.manager.fetch.size.max, kafka.consumer.fetch.manager.records.lag.avg, kafka.consumer.fetch.manager.records.lag.max, kafka.consumer.fetch.manager.records.lead.avg, kafka.consumer.fetch.manager.records.lead.min, kafka.consumer.fetch.manager.records.per.request.avg

## Critical Issues

No critical issues found.

## Warnings

- WARNING metrics metric snapshots NaN: Textual NaN values were preserved and inventoried (expected=0 textual NaN values; actual=680)
- WARNING requests.json pilot-v1-20260728-093751-baseline-normal-i1-r23 latencyMs: Timestamp-derived duration differs from recorded latency beyond 1 ms tolerance (expected=198; actual=200)
- WARNING requests.json pilot-v1-20260728-093751-fraud-http-error-baseline-i1-r12 latencyMs: Timestamp-derived duration differs from recorded latency beyond 1 ms tolerance (expected=181; actual=179)
- WARNING requests.json pilot-v1-20260728-093751-fraud-http-error-baseline-i1-r13 latencyMs: Timestamp-derived duration differs from recorded latency beyond 1 ms tolerance (expected=106; actual=104)
- WARNING requests.json pilot-v1-20260728-093751-fraud-http-error-baseline-i3-r19 latencyMs: Timestamp-derived duration differs from recorded latency beyond 1 ms tolerance (expected=200; actual=202)
- WARNING requests.json pilot-v1-20260728-093751-fraud-timeout-controlled-i2-r15 latencyMs: Timestamp-derived duration differs from recorded latency beyond 1 ms tolerance (expected=95; actual=97)
- WARNING requests.json pilot-v1-20260728-093751-fraud-timeout-controlled-i2-r21 latencyMs: Timestamp-derived duration differs from recorded latency beyond 1 ms tolerance (expected=105; actual=103)
- WARNING requests.json pilot-v1-20260728-093751-idempotency-none-concurrent-i2-r27 latencyMs: Timestamp-derived duration differs from recorded latency beyond 1 ms tolerance (expected=204; actual=202)
- WARNING requests.json pilot-v1-20260728-093751-idempotency-non-atomic-concurrent-i3-r21 latencyMs: Timestamp-derived duration differs from recorded latency beyond 1 ms tolerance (expected=290; actual=292)
- WARNING scenario-summary.json idempotency-atomic-restart-replay totalRequests: Skipped scenario summary contains protocol-defined zero; treat as skipped/unavailable rather than measured zero (expected=skipped; actual=0)
- WARNING scenario-summary.json idempotency-atomic-restart-replay successfulRequests: Skipped scenario summary contains protocol-defined zero; treat as skipped/unavailable rather than measured zero (expected=skipped; actual=0)
- WARNING scenario-summary.json idempotency-atomic-restart-replay failedRequests: Skipped scenario summary contains protocol-defined zero; treat as skipped/unavailable rather than measured zero (expected=skipped; actual=0)
- WARNING scenario-summary.json idempotency-atomic-restart-replay minimumLatencyMs: Skipped scenario summary contains protocol-defined zero; treat as skipped/unavailable rather than measured zero (expected=skipped; actual=0)
- WARNING scenario-summary.json idempotency-atomic-restart-replay maximumLatencyMs: Skipped scenario summary contains protocol-defined zero; treat as skipped/unavailable rather than measured zero (expected=skipped; actual=0)
- WARNING scenario-summary.json idempotency-atomic-restart-replay meanLatencyMs: Skipped scenario summary contains protocol-defined zero; treat as skipped/unavailable rather than measured zero (expected=skipped; actual=0)
- WARNING scenario-summary.json idempotency-atomic-restart-replay medianLatencyMs: Skipped scenario summary contains protocol-defined zero; treat as skipped/unavailable rather than measured zero (expected=skipped; actual=0)
- WARNING scenario-summary.json idempotency-atomic-restart-replay p95LatencyMs: Skipped scenario summary contains protocol-defined zero; treat as skipped/unavailable rather than measured zero (expected=skipped; actual=0)
- WARNING scenario-summary.json idempotency-atomic-restart-replay p99LatencyMs: Skipped scenario summary contains protocol-defined zero; treat as skipped/unavailable rather than measured zero (expected=skipped; actual=0)

## Informational Findings

- INFO requests.json evt-pay-ea4c2f32-62fe-41a0-9008-fdf28ca9ee39 eventId: Duplicate event ID repeats the same payment context (expected=single or consistent duplicate; actual=25)
- INFO requests.json evt-pay-8e9328bb-0003-4123-8e00-04a1a1cf048d eventId: Duplicate event ID repeats the same payment context (expected=single or consistent duplicate; actual=24)
- INFO requests.json evt-pay-241148f5-0aa6-4a60-8a75-f3138b625d94 eventId: Duplicate event ID repeats the same payment context (expected=single or consistent duplicate; actual=22)
- INFO requests.json evt-pay-dcbce3c9-5958-4b12-bc16-2782d09a061d eventId: Duplicate event ID repeats the same payment context (expected=single or consistent duplicate; actual=30)
- INFO requests.json evt-pay-82930493-0eb7-4a96-9f0d-a036f2a35561 eventId: Duplicate event ID repeats the same payment context (expected=single or consistent duplicate; actual=30)
- INFO requests.json evt-pay-9da27672-255a-4742-96fd-4aa691942463 eventId: Duplicate event ID repeats the same payment context (expected=single or consistent duplicate; actual=30)
- INFO requests.json evt-pay-980ee0b9-5b05-4db4-8e35-66077129734d eventId: Duplicate event ID repeats the same payment context (expected=single or consistent duplicate; actual=2)
- INFO requests.json evt-pay-f7366caf-94e8-4b3a-8b0d-1dd3cc488abb eventId: Duplicate event ID repeats the same payment context (expected=single or consistent duplicate; actual=2)
- INFO requests.json evt-pay-85f83088-23cc-43a0-9795-fd499f2d6fc5 eventId: Duplicate event ID repeats the same payment context (expected=single or consistent duplicate; actual=2)

## Artifacts

- DATASET_VALIDATION_REPORT.md
- validation-summary.json
- file-inventory.csv
- checksum-verification.csv
- schema-findings.csv
- consistency-findings.csv
- identifier-findings.csv
- temporal-findings.csv
- missing-data-findings.csv
- nan-inventory.csv
- scenario-coverage.csv
- summary-recalculation.csv
- raw-file-checksums.sha256

No scientific conclusions are drawn in this validation report.
