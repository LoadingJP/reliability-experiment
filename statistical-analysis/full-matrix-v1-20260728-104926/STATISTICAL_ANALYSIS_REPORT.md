# Statistical Analysis Report

Run ID: full-matrix-v1-20260728-104926

## Provenance

- Starting analysis commit: 9bf5e5a8fccb7590c29d428a559bbe4dd974e7f7
- Analysis branch: feature/statistical-analysis
- Dataset path: C:\Users\13462\EB2 NIW MICROSERVICES\research-data\full-matrix-v1\full-matrix-v1-20260728-104926
- Dataset validation verdict inherited: PASS.
- Analysis-output verification verdict inherited: PASS.
- Dataset integrity before/after: raw-dataset-integrity-before.sha256 and raw-dataset-integrity-after.sha256 are generated from the nine raw files.

## Dataset Overview

- Configured scenarios: 42.
- Scenario status counts: PASSED=39, FAILED=0, SKIPPED=3.
- Request rows: 13580.
- Unsuccessful request observations: 6931; these are handled request outcomes, not scenario-level FAILED statuses.
- Configured iterations represented in measured rows: 1,2,3,4,5.

## Methods

The package uses descriptive statistics, protocol-defined comparison groups, descriptive effect sizes, and paired bootstrap confidence intervals over matched iterations. No formal hypothesis tests or p-value claims are made. The observational unit for uncertainty intervals is the iteration; request rows are used for descriptive distributions.

## Outputs

- Descriptive-statistics rows: 42.
- Comparisons completed: 26.
- Effect-size rows: 234.
- Confidence-interval rows: 156.
- Hypothesis tests performed: 0; see hypothesis-tests.csv for justification.
- Multiple-comparison policy: no p-value family was generated; comparisons are descriptive and traceable.
- Generated figure count: 8 copied verified SVG figures plus figure-data CSVs.
- Result traceability rows: 1511.

## Primary Findings

- Dataset scope: 42 configured scenarios, 13580 request rows, 3 skipped restart-replay scenarios.
- Request outcomes: 6931 request observations were classified unsuccessful, while scenario-level FAILED count was 0.
- Retry amplification: observed HTTP error amplification was 3 for naive retry versus 1 for baseline in the same fault family.
- HTTP idempotency: atomic concurrent duplicate handling recorded 295 prevented duplicates; non-atomic concurrent handling recorded 0 prevented duplicates.
- Kafka redelivery: non-idempotent post-ledger redelivery recorded 8 duplicate ledger effects; idempotent post-ledger redelivery recorded 0.
- Latency range: observed mean latency ranged from 20.778 ms in fraud-timeout-coordinated to 4036.4 ms in fraud-slow-baseline.
- Inference policy: no statistical-significance claims are made; effect sizes and iteration-level bootstrap intervals are descriptive.

## Treatment Of Missing And Skipped Data

Skipped restart-replay scenarios are reported separately and excluded from measured comparisons. Missing optional fields remain blank. Raw textual NaN values occur only in raw metric snapshots and are not treated as finite measurements.

## Defects And Fixes

No genuine statistical-analysis defect was discovered during package generation. No raw dataset file was modified and no experiment was rerun.

## Readiness

The results package is ready to support research-paper drafting, subject to the limitations documented in limitations-and-threats.md. It is not a full research paper and does not contain immigration advocacy language.
