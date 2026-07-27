# Smoke Dataset Validation Report

Run ID: smoke-v1-20260727-085536

Dataset path: C:\Users\13462\EB2 NIW MICROSERVICES\research-data\smoke-v1\smoke-v1-20260727-085536

Checksum manifest: C:\Users\13462\EB2 NIW MICROSERVICES\research-data\smoke-v1\smoke-v1-20260727-085536.sha256

Validation artifacts: C:\Users\13462\EB2 NIW MICROSERVICES\reliability-data-validation\validation\smoke-v1-20260727-085536

Raw data policy: the dataset was treated as read-only. This validation created reports only and did not copy, edit, reorder, regenerate, or overwrite raw CSV/JSON files.

## Summary

| Check area | Result |
|---|---:|
| Required files | PASS |
| Schema/file/JSON/CSV errors | 0 |
| Identifier integrity errors | 0 |
| Temporal integrity errors | 0 |
| Cross-file consistency errors | 0 |
| Missing-data errors | 0 |
| Requests | 31 |
| Scenarios | 6 |
| PASSED scenarios | 5 |
| FAILED scenarios | 1 |
| SKIPPED scenarios | 0 |

## Required Files

| File | Classification | Bytes |
|---|---|---:|
| run-metadata.json | PRESENT_NONEMPTY | 5078 |
| environment.json | PRESENT_NONEMPTY | 476 |
| requests.csv | PRESENT_NONEMPTY | 10636 |
| requests.json | PRESENT_NONEMPTY | 51117 |
| metrics-before.json | PRESENT_NONEMPTY | 1579226 |
| metrics-after.json | PRESENT_NONEMPTY | 1579925 |
| scenario-summary.csv | PRESENT_NONEMPTY | 1148 |
| scenario-summary.json | PRESENT_NONEMPTY | 3968 |
| failures.json | PRESENT_NONEMPTY | 375 |

## JSON Validation

| File | UTF-8 | Parses | Duplicate keys | Expected fields |
|---|---|---|---:|---|
| run-metadata.json | PASS | PASS | 0 | PASS |
| environment.json | PASS | PASS | 0 | PASS |
| requests.json | PASS | PASS | 0 | PASS |
| metrics-before.json | PASS | PASS | 0 | PASS |
| metrics-after.json | PASS | PASS | 0 | PASS |
| scenario-summary.json | PASS | PASS | 0 | PASS |
| failures.json | PASS | PASS | 0 | PASS |

Every JSON file parsed successfully as UTF-8. No duplicate JSON keys were detected. Expected top-level fields were present for object files and expected per-record fields were present for array files.

## CSV Validation

| File | Header | Row lengths | Data rows |
|---|---|---|---:|
| requests.csv | PASS | PASS | 31 |
| scenario-summary.csv | PASS | PASS | 6 |

CSV headers, comma delimiter parsing, row lengths, required columns, numeric columns, boolean columns, and timestamp columns were validated. Malformed rows: none.

## Identifier Integrity

Run ID consistency: PASS.

Scenario ID consistency: PASS.

Request ID uniqueness: PASS, all 31 request IDs are unique.

Event ID consistency: PASS, every nonblank payment ID maps to evt- plus the payment ID.

Idempotency-key behavior: PASS, NONE scenarios have no key and idempotency-atomic-concurrent uses one shared nonblank key.

Iteration numbering: PASS, all measured rows use iteration 1 and zero-based request indexes are contiguous within each scenario.

Duplicate identifiers: one duplicate payment ID is expected in the atomic idempotency scenario because duplicate responses replay the original payment ID; no duplicate request IDs were found.

## Temporal Integrity

Run window: 2026-07-27T14:00:18.130877500Z to 2026-07-27T14:03:15.056925200Z.

All run, request, metric, and failure timestamps parsed. Request end times were not before start times. Latencies were nonnegative. Scenario lifecycle timestamps fell within the run window.

## Cross-File Consistency

requests.csv and requests.json contain the same 31 request IDs and matching comparable fields, including HTTP status, payment IDs, duplicate flags, and latency values.

scenario-summary.csv and scenario-summary.json contain the same 6 scenarios and matching totals, success counts, failure counts, duplicate counts, and scenario statuses.

Request-derived checks against summaries passed for totals, success/failure counts, success rate, latency aggregates, distinct payment IDs, duplicate responses, and conflicts. Metric-derived fields are preserved but were not recomputed from request rows.

## Missing Data Validation

Null values were not treated as zero in comparable CSV/JSON fields. JSON nulls are represented as blanks in CSV where applicable.

Skipped scenarios: none.

Unavailable metrics: no metric collection error placeholders were detected, and validation did not synthesize missing metric values.

Failures retain error information:
- fraud-slow-controlled scenario: IllegalStateException - Ledger entry for evt-pay-07725558-482b-45e4-b3f2-c260e2c51ebb was not observed before timeout

## Protocol Compliance

Protocol file checked: EXPERIMENT_PROTOCOL_V1.md.

Configuration checked: experiment-runner/config/smoke-v1.yml.

The protocol declares smoke-v1.yml as a six-scenario smoke configuration. Every scenario configured in smoke-v1.yml appears in the run metadata and result summaries.

| Scenario | Classification | Request count | Skip reason |
|---|---|---:|---|
| baseline-normal | PASSED | 6 |  |
| fraud-slow-baseline | PASSED | 6 |  |
| fraud-slow-naive-retry | PASSED | 6 |  |
| fraud-slow-controlled | FAILED | 6 |  |
| idempotency-atomic-concurrent | PASSED | 6 |  |
| kafka-redelivery-idempotent | PASSED | 1 |  |

Failed scenario records are preserved and not interpreted as scientific outcomes:
- fraud-slow-controlled classified as FAILED

## Recommendation

ACCEPT_WITH_WARNINGS

The dataset is complete, parseable, internally consistent, and preserves failure details, but it contains one or more non-PASSED scenario statuses that should be reviewed before treating the smoke gate as clean.

This recommendation is limited to dataset validation and pilot-readiness gating. It does not interpret research results or draw scientific conclusions.

## Generated Files

- DATASET_VALIDATION_REPORT.md
- validation-summary.json
- schema-findings.csv
- consistency-findings.csv
- identifier-findings.csv
- temporal-findings.csv
- missing-data-findings.csv
- scenario-coverage.csv
