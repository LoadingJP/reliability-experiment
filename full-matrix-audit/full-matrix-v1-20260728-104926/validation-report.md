# Version 1 Full Reliability Experiment Validation Report

Run ID: full-matrix-v1-20260728-104926
Dataset: C:\Users\13462\EB2 NIW MICROSERVICES\research-data\full-matrix-v1\full-matrix-v1-20260728-104926
Checksum manifest: C:\Users\13462\EB2 NIW MICROSERVICES\research-data\full-matrix-v1\full-matrix-v1-20260728-104926.sha256
Audit directory: C:\Users\13462\EB2 NIW MICROSERVICES\reliability-full-matrix-validation\full-matrix-audit\full-matrix-v1-20260728-104926
Generated at UTC: 2026-07-29T15:46:11.1397508+00:00

## 1. Validation Verdict

Verdict: PASS

Blocking errors: 0
Warnings: 0

## 2. Warnings

None.

## 3. Errors

None.

## 4. Integrity Checks

All required primary files were present: run-metadata.json, environment.json, requests.csv, requests.json, metrics-before.json, metrics-after.json, scenario-summary.csv, scenario-summary.json, failures.json.
File inventory contained 9 files and no unexpected files in the primary dataset.
JSON parse checks passed for all JSON outputs. CSV header and field-count checks passed for requests.csv and scenario-summary.csv.
Run ID consistency passed across requests, summaries, metrics, failures, and metadata.
No placeholder-like values were found in dataset JSON values or CSV cells.

## 5. Checksum Verification

Manifest entries checked: 9. Mismatches: 0.
All manifest SHA256 values matched the current dataset files.

## 6. Scenario Verification

Configured scenarios: 42. Summary rows: 42.
Status counts: PASSED=39, FAILED=0, SKIPPED=3.
Each configured scenario appears exactly once in scenario-summary.*. The three skipped restart-replay scenarios have retained skip reasons and matching SKIPPED records in failures.json.

## 7. Request Verification

Request rows: requests.csv=13580, requests.json=13580, expected=13580.
Every non-skipped scenario contains iterations 1 through 5 with the configured request count per iteration. Skipped scenarios contain zero request rows.
Request IDs are nonblank, unique, and match the run/scenario/iteration/request-index format. No duplicated request IDs were found.
Failed request rows: 6931. Failed rows without error_type/error_message: 0.
All latency values are non-negative.

## 8. Raw-Summary Verification

Scenario summaries were independently derived from requests.json, metrics-before.json, metrics-after.json, and failures.json using the runner summarizer rules for counts, latency summaries, distinct payment IDs, duplicate responses, conflicts, fraud-call deltas, retry amplification, ledger metrics, prevented duplicates, status, and skip reason.
Raw-summary mismatches found: 0.
requests.csv matches requests.json for exported fields. scenario-summary.csv matches scenario-summary.json for exported fields.

## 9. Timestamp Verification

Run startedAt: 2026-07-28T16:06:07.464930200Z
Run completedAt: 2026-07-28T16:29:21.131368100Z
Environment capturedAt: 2026-07-28T16:06:07.464930200Z
Request start/end timestamps parse successfully, each request ends at or after it starts, and request timestamps fall within the run interval. Metric before/after timestamps are chronological for each executed scenario.

## 10. Dataset Suitability for Statistical Analysis

Dataset is suitable for downstream statistical analysis from an integrity, completeness, reproducibility, and internal-consistency standpoint. This validation does not perform statistical analysis or interpret scientific findings.

## Notes

The run metadata records execution branch feature/full-matrix-execution at commit 7d932044113170a6cc86ecbe507f2a2db2fe9956. This validation documentation was produced from the validation worktree and does not alter the experiment dataset.
Quoted textual NaN values are preserved only in raw Actuator metric snapshots: metrics-before.json=984, metrics-after.json=1008. Derived outputs contain zero quoted textual NaN values.
